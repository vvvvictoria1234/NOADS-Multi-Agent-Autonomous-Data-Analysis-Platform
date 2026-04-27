package com.noads.config;

import io.netty.channel.ChannelOption;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

/**
 * Single WebClient pre-configured to call the Python FastAPI backend.
 *
 * Why WebClient (and not RestTemplate): the Python `/run` endpoint streams SSE
 * frames indefinitely. RestTemplate buffers, WebClient handles flux of bytes
 * natively. The same client is used for non-streaming JSON calls too — there's
 * no benefit to maintaining two different HTTP stacks.
 */
@Configuration
public class WebClientConfig {

    @Bean(name = "pythonWebClient")
    public WebClient pythonWebClient(NoadsProperties props) {
        int timeout = props.getPython().getTimeoutSeconds();
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, timeout * 1000)
                // Read timeout is intentionally generous: most calls finish
                // fast, but `/internal/probe` may scan a multi-MB CSV. The SSE
                // stream uses its own dedicated path that bypasses timeouts.
                .responseTimeout(Duration.ofSeconds(timeout));

        return WebClient.builder()
                .baseUrl(props.getPython().getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                // 16 MB max in-memory buffer for non-streaming responses (e.g.
                // Python returning a large probe payload). Streaming endpoints
                // bypass this since they read as a Flux.
                .codecs(c -> c.defaultCodecs().maxInMemorySize(16 * 1024 * 1024))
                .build();
    }
}
