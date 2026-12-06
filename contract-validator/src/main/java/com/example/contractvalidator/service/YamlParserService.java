package com.example.contractvalidator.service;

import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;

import java.util.Map;

@Service
public class YamlParserService {

    public Map<String, Object> parse(String yamlContent) {

        Yaml yaml = new Yaml();

        return yaml.load(yamlContent);
    }
}