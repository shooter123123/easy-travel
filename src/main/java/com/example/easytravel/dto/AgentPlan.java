package com.example.easytravel.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AgentPlan {
    /** 本次智能体要达成的总体目标 */
    private String globalGoal;

    /** 分步规划 */
    private List<String> steps;
}
