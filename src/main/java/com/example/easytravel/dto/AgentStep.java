package com.example.easytravel.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true) // 忽略模型返回的额外字段，提升鲁棒性
public class AgentStep {
    private int id;

    /** Thought: 当前这一步你在想什么（CoT 思考） */
    private String thought;

    private String action;

    @JsonProperty("action_input")
    @JsonAlias("actionInput")
    private String actionInput;

    private Boolean finish;
}
