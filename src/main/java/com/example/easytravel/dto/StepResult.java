package com.example.easytravel.dto;

import lombok.Data;

@Data
public class StepResult {
    private int id;
    private String action;
    private String thought;
    private String observation;

    // 你在代码里是手动 new 的，所以这个构造保留没问题
    public StepResult(int id, String action, String thought, String observation) {
        this.id = id;
        this.action = action;
        this.thought = thought;
        this.observation = observation;
    }

    // 建议顺手加一个无参构造（以后如果想从 JSON 反序列化就更方便）
    public StepResult() {
    }
}
