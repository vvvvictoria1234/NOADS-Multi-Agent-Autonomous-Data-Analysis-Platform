package com.noads.controller;

import com.noads.service.SkillCatalogService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Skill / agent catalog endpoints. business-layer §5.2 "Skill 与系统元数据".
 * Proxies to Python; results are cached briefly in SkillCatalogService.
 */
@RestController
@RequestMapping("/api/v1")
public class SkillController {

    private final SkillCatalogService catalog;

    public SkillController(SkillCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/skills")
    public List<Map<String, Object>> listSkills() {
        return catalog.listSkills();
    }

    @GetMapping("/skills/{name}")
    public Map<String, Object> getSkill(@PathVariable String name) {
        return catalog.getSkill(name);
    }

    @GetMapping("/agents")
    public List<Map<String, Object>> listAgents() {
        return catalog.listAgents();
    }
}
