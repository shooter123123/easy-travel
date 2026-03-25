package com.example.easytravel.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class TavilyUsageResponse {
  private Key key;
  private Account account;

  @Data
  public static class Key {
    private int usage;
    private int limit;
  }

  @Data
  public static class Account {
    @JsonProperty("current_plan")
    private String currentPlan;

    @JsonProperty("plan_usage")
    private int planUsage;

    @JsonProperty("plan_limit")
    private int planLimit;

    @JsonProperty("paygo_usage")
    private int paygoUsage;

    @JsonProperty("paygo_limit")
    private int paygoLimit;
  }
}
