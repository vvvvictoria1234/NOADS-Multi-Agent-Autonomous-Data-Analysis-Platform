import os
import platform
import sys
from typing import Annotated
import subprocess
from langchain_core.tools import tool

from ..logger import setup_logger
from ..config import WORKING_DIRECTORY,CONDA_ENV

# Initialize logger
logger = setup_logger()

# Auto-prepended to every execute_code payload. Reasons:
#   1. Force the child Python's stdout/stderr to UTF-8. On Windows it defaults
#      to GBK and any CJK / '¥' / curly-quote print() blows up our subprocess
#      decoder (we saw `subprocess._readerthread` die with UnicodeDecodeError
#      and leak result.stdout=None up the chain).
#   2. matplotlib on Windows defaults to DejaVu Sans (no CJK glyphs) -> labels
#      render as [] boxes. Forcing Microsoft YaHei / SimHei fixes it.
#   3. "Agg" backend avoids the subprocess trying to open a GUI window.
#   4. try/except means each block is a no-op when its target isn't imported
#      or isn't installed — never breaks non-chart code.
_CODE_PREAMBLE = (
    "# --- auto-injected by execute_code ---\n"
    "import sys as _noads_sys\n"
    "try:\n"
    "    _noads_sys.stdout.reconfigure(encoding='utf-8', errors='replace')\n"
    "    _noads_sys.stderr.reconfigure(encoding='utf-8', errors='replace')\n"
    "except Exception:\n"
    "    pass\n"
    "try:\n"
    "    import matplotlib as _noads_mpl\n"
    "    _noads_mpl.use('Agg')\n"
    "    import matplotlib.pyplot as _noads_plt\n"
    "    _noads_plt.rcParams['font.sans-serif'] = ["
    "'Microsoft YaHei', 'SimHei', 'Noto Sans CJK SC', 'DejaVu Sans']\n"
    "    _noads_plt.rcParams['axes.unicode_minus'] = False\n"
    "except ImportError:\n"
    "    pass\n"
    "# --- end auto-injection ---\n\n"
)

# Ensure the storage directory exists
if not os.path.exists(WORKING_DIRECTORY):
    os.makedirs(WORKING_DIRECTORY)
    logger.info(f"Created storage directory: {WORKING_DIRECTORY}")

def get_platform_specific_command(command: str) -> tuple:
    """Build the shell command that runs `command` inside the right env.

    We used to wrap with `conda run -n {CONDA_ENV} ...`, but on Windows
    `conda run` decodes the child's stdout as GBK and dies on non-GBK bytes
    (e.g. CJK output, '¥', curly quotes). Since main.py is already running
    inside the target conda env, `python` on PATH resolves to the correct
    interpreter — no conda run needed. We swap any leading bare `python` for
    `sys.executable` (an absolute path) so this still works even if some
    caller forgot to activate.
    """
    cmd = command
    if cmd.startswith("python "):
        cmd = f'"{sys.executable}" ' + cmd[len("python "):]

    system = platform.system().lower()
    if system == "windows":
        return (cmd, True, None)
    return (cmd, True, "/bin/bash")


@tool
def execute_code(
    input_code: Annotated[str, "The Python code to execute."],
    codefile_name: Annotated[str, "The Python code file name or full path."] = 'code.py',
    timeout: Annotated[int | None, "Execution timeout in seconds. None = no limit."] = None,
    memory_mb: Annotated[int | None, "Memory limit in MB (Linux only). None = no limit."] = None,
    progress_timeout: Annotated[int | None, "Timeout only if no output for N seconds. Good for ML/DL."] = None,
) -> Annotated[dict, "Execution result including output and file path"]:
    """
    Execute Python code in a specified conda environment and return the result.

    This function takes Python code as input, writes it to a file, executes it in the specified
    conda environment, and returns the output or any errors encountered during execution.

    Security features:
    - Code is scanned for dangerous patterns before execution
    - Optional timeout and memory limits
    - Output is truncated if too large

    Args:
        input_code: The Python code to execute.
        codefile_name: File name to save the code (default: code.py).
        timeout: Fixed timeout in seconds. None = no limit.
        memory_mb: Memory limit in MB (Linux only). None = no limit.
        progress_timeout: Timeout only if no stdout for N seconds (for long-running ML/DL).

    Returns:
        Dictionary with result status, output/error, and file path.
    """
    from .tool_config import TOOL_CONFIG
    from .security import SecurityScanner, ResourceLimiter

    code_file_path = None
    try:
        # === SECURITY SCAN ===
        if TOOL_CONFIG.enable_security_scan:
            scan_result = SecurityScanner.scan_code(input_code)
            if not scan_result.is_safe:
                logger.warning(f"Security scan blocked code: {scan_result.violations}")
                return {
                    "result": "Security violation",
                    "error": f"Code blocked: {'; '.join(scan_result.violations)}",
                    "file_path": None
                }
            if scan_result.warnings:
                logger.info(f"Security scan warnings: {scan_result.warnings}")

        # Ensure WORKING_DIRECTORY exists
        os.makedirs(WORKING_DIRECTORY, exist_ok=True)
        
        # Handle codefile_name, ensuring it's a valid path
        if os.path.isabs(codefile_name):
            code_file_path = codefile_name
        else:
            if WORKING_DIRECTORY not in codefile_name:
                code_file_path = os.path.join(WORKING_DIRECTORY, codefile_name)
            else:
                code_file_path = codefile_name

        # Normalize the path for the current platform
        code_file_path = os.path.normpath(code_file_path)

        # Ensure the parent directory exists (agent may target a subdirectory
        # like data/code/ that hasn't been created yet). Skip if the path is a
        # bare filename whose dirname would be "" — os.makedirs("") errors.
        parent = os.path.dirname(code_file_path)
        if parent:
            os.makedirs(parent, exist_ok=True)

        logger.info(f"Code will be written to file: {code_file_path}")

        # Write the code to the file with UTF-8 encoding. The CJK-font preamble
        # is prepended so any matplotlib figure renders Chinese labels correctly.
        with open(code_file_path, 'w', encoding='utf-8') as code_file:
            code_file.write(_CODE_PREAMBLE)
            code_file.write(input_code)
        
        logger.info(f"Code has been written to file: {code_file_path}")
        
        # Get platform-specific command
        python_cmd = f"python {codefile_name}"
        full_command, shell, executable = get_platform_specific_command(python_cmd)
        
        logger.info(f"Executing command: {full_command}")
        
        # === EXECUTE WITH RESOURCE LIMITS ===
        limiter = ResourceLimiter(
            timeout=timeout,
            memory_mb=memory_mb,
            progress_timeout=progress_timeout,
        )
        
        try:
            result = limiter.execute(
                command=full_command,
                cwd=WORKING_DIRECTORY,
                shell=shell,
                executable=executable,
            )
        except TimeoutError as e:
            logger.error(f"Execution timeout: {e}")
            return {
                "result": "Timeout",
                "error": str(e),
                "file_path": code_file_path
            }
        
        # Capture standard output and error output
        output = result.stdout
        error_output = result.stderr
        
        if result.returncode == 0:
            logger.info("Code executed successfully")
            return {
                "result": "Code executed successfully",
                "output": output + "\n\nIf you have completed all tasks, respond with FINAL ANSWER.",
                "file_path": code_file_path
            }
        else:
            logger.error(f"Code execution failed: {error_output}")
            return {
                "result": "Failed to execute",
                "error": error_output,
                "file_path": code_file_path
            }
    except Exception as e:
        logger.exception("An error occurred while executing code")
        return {
            "result": "Error occurred",
            "error": str(e),
            "file_path": code_file_path if 'code_file_path' in locals() else "Unknown"
        }

@tool
def execute_command(
    command: Annotated[str, "Command to be executed."]
) -> Annotated[str, "Output of the command."]:
    """
    Execute a command in a specified Conda environment and return its output.

    This function activates a Conda environment, executes the given command,
    and returns the output or any errors encountered during execution.
    Please use pip to install the package.

    """
    try:
        # Get platform-specific command
        full_command, shell, executable = get_platform_specific_command(command)
        
        logger.info(f"Executing command: {command}")
        
        # Execute the command and capture the output
        result = subprocess.run(
            full_command,
            shell=shell,
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            executable=executable,
            cwd=WORKING_DIRECTORY
        )
        logger.info("Command executed successfully")
        return result.stdout
    except subprocess.CalledProcessError as e:
        logger.error(f"Error executing command: {e.stderr}")
        return f"Error: {e.stderr}"

logger.info("Module initialized successfully")

@tool
def list_directory(directory: Annotated[str, "Path to the directory to list."]
) -> Annotated[str, "Contents of the directory"]:
    """List the contents of the specified directory."""
    try:
        if not directory:
            directory = WORKING_DIRECTORY
        logger.info(f"Listing contents of directory: {directory}")
        contents = os.listdir(directory)
        return f"Directory contents:\n" + "\n".join(contents)
    except Exception as e:
        return f"Error: {str(e)}"