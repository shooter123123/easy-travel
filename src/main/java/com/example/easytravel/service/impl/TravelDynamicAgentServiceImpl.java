package com.example.easytravel.service.impl;

import com.example.easytravel.dto.AgentPlan;
import com.example.easytravel.dto.AgentStep;
import com.example.easytravel.dto.ChatResponseDTO;
import com.example.easytravel.dto.StepResult;
import com.example.easytravel.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Slf4j
@Service
public class TravelDynamicAgentServiceImpl implements TravelDynamicAgentService {

    private static final String ACTION_FINISH = "finish";

    /**
     * 最大步数从配置读取，便于调参：
     * easytravel.agent.max-steps=8
     */
    @Value("${easytravel.agent.max-steps:8}")
    private int maxAgentSteps;

    private final ChatModel chatModel;
    private final PromptTemplate dynamicAgentSystemPrompt;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final MessageChatMemoryAdvisor messageChatMemoryAdvisor;
    private final TravelChatService chatService;
    private final TravelRAGService ragService;
    private final WebSearchService webSearchService;
    private final TravelMcpService mcpService;
    private final TravelToolsService toolService;

    public TravelDynamicAgentServiceImpl(
            @Qualifier("dashscopeChatModel") ChatModel chatModel,
            @Qualifier("dynamicAgentSystemPrompt") PromptTemplate dynamicAgentSystemPrompt,
            MessageChatMemoryAdvisor messageChatMemoryAdvisor,
            TravelChatService chatService,
            TravelRAGService ragService,
            WebSearchService webSearchService,
            TravelMcpService mcpService,
            TravelToolsService toolService
    ) {
        this.chatModel = chatModel;
        this.dynamicAgentSystemPrompt = dynamicAgentSystemPrompt;
        this.messageChatMemoryAdvisor = messageChatMemoryAdvisor;
        this.chatService = chatService;
        this.ragService = ragService;
        this.webSearchService = webSearchService;
        this.mcpService = mcpService;
        this.toolService = toolService;
    }

    // ========================================================================
    // 对外主入口（仅流式输出）
    // ========================================================================

    @Override
    public Flux<String> runDynamicAgent(String chatId, String userQuery) {
        // 只把“最终回答”改成流式；规划 + Agent Loop 仍然是同步执行
        return Flux.defer(() -> {
            try {
                // 1. 当前日期 & 星期，用于注入 System Prompt
                LocalDate today = LocalDate.now();
                String currentDate = today.toString();
                String currentWeekday = today
                        .getDayOfWeek()
                        .getDisplayName(TextStyle.FULL, Locale.CHINA);

                log.debug("Agent Context Date set to: {}", currentDate);

                // 2. 基于当前日期构建本次调用专用的 Agent ChatClient
                ChatClient agentClient = buildAgentClient(currentDate, currentWeekday);

                // 3. Step 1：规划阶段（AgentPlan）
                AgentPlan plan = runPlanning(agentClient, chatId, userQuery, currentDate);
                if (plan == null) {
                    return Flux.just("旅行智能体暂时无法规划本次问题，请稍后重试或改用普通对话功能。");
                }

                // 4. Step 2：Agent Loop（动态调用工具）
                List<StepResult> stepResults = runAgentLoop(agentClient, chatId, userQuery, plan);

                // 5. Step 3：汇总 Thought + Action + Observation，生成最终回答（流式）
                return runFinalAnswer(userQuery, plan, stepResults);
            } catch (Exception e) {
                log.error("Dynamic Agent 运行异常", e);
                // 对用户只返回概括性错误信息，避免暴露内部细节
                return Flux.just("旅行智能体内部出错了，请稍后重试或改用普通对话功能。");
            }
        });
    }

    // ========================================================================
    // Step 1：规划阶段（AgentPlan）
    // ========================================================================

    /**
     * 构建带有当前日期上下文的 Agent ChatClient（用于规划 + Step Loop）
     */
    private ChatClient buildAgentClient(String currentDate, String currentWeekday) {
        // 直接对模板字符串做占位符替换（{current_date} / {current_weekday}）
        String systemTemplate = dynamicAgentSystemPrompt.getTemplate();
        String systemPrompt = systemTemplate
                .replace("{current_date}", currentDate)
                .replace("{current_weekday}", currentWeekday);

        return ChatClient.builder(chatModel)
                .defaultSystem(systemPrompt)
                .defaultAdvisors(messageChatMemoryAdvisor)
                .build();
    }

    /**
     * 规划阶段：让模型输出 AgentPlan
     */
    private AgentPlan runPlanning(ChatClient agentClient, String chatId, String userQuery, String currentDate) {
        try {
            String planningJsonRaw = agentClient.prompt()
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))
                    .user("""
                            【重要上下文：当前系统日期是 %s】

                            用户问题如下：
                            %s

                            你现在处于【规划模式】：

                            1. 请在 thought 字段中，用中文进行思维链分析，理解用户真实意图，并基于当前日期精确解析
                               “今天 / 明天 / 周末 / 下周一”等相对时间为**具体日期（YYYY-MM-DD）**。
                            2. 在完成思考后，输出一个 AgentPlan JSON 对象，推荐结构为：

                               {
                                 "planId": "plan-1",
                                 "globalGoal": "用一句话总结你对用户需求的总体目标（中文）",
                                 "steps": [
                                   "步骤1：...",
                                   "步骤2：..."
                                 ],
                                 "thought": "对整体任务拆解和时间理解的说明（中文）"
                               }

                            约束要求：
                            - 必须返回**单个合法 JSON 对象**；
                            - 不要输出任何多余文字、注释或代码块标记；
                            - 至少包含字段：globalGoal, steps, id, thought；
                            - 可以包含额外字段（例如 action / actionInput），但必须保证 JSON 语法正确。
                            """.formatted(currentDate, userQuery))
                    .call()
                    .content();

            log.debug("=== [Step 1] PLAN (raw json) ===\n{}", planningJsonRaw);

            // 尝试从输出中截取第一个 {...} JSON 段，增强鲁棒性
            String planningJson = extractFirstJsonObject(planningJsonRaw);

            return objectMapper.readValue(planningJson, AgentPlan.class);
        } catch (Exception e) {
            log.error("生成规划 AgentPlan 失败", e);
            return null;
        }
    }

    // ========================================================================
    // Step 2：Agent Loop（动态工具调用）
    // ========================================================================

    /**
     * Agent 主循环：每步调用 requestNextStep → executeAction
     */
    private List<StepResult> runAgentLoop(ChatClient agentClient,
                                          String chatId,
                                          String userQuery,
                                          AgentPlan plan) {
        List<StepResult> stepResults = new ArrayList<>();
        int currentStepId = 1;

        while (currentStepId <= maxAgentSteps) {

            AgentStep step = requestNextStep(
                    agentClient,
                    chatId,
                    userQuery,
                    plan.getGlobalGoal(),
                    stepResults,
                    currentStepId
            );

            if (step == null) {
                log.warn("=== [Agent Loop] 第 {} 步规划结果为空，提前结束 ===", currentStepId);
                break;
            }

            if (step.getId() == 0) {
                step.setId(currentStepId);
            }

            String normalizedAction = normalizeAction(step.getAction());

            // 如果是 chat：执行一次对话，然后跳出循环，后面直接走 finalAnswer
            if ("chat".equals(normalizedAction)) {
                String observation = executeAction(chatId, step);

                log.debug("=== [Agent Loop] Step {} Observation (CHAT) ===\n{}",
                        step.getId(), observation);

                stepResults.add(new StepResult(
                        step.getId(),
                        normalizedAction,
                        step.getThought(),
                        observation
                ));

                log.debug("=== [Agent Loop] 模型选择 chat，与用户对话一次后立即结束 Agent 流程，进入最终总结阶段 ===");
                break;
            }

            boolean finishFlag = Boolean.TRUE.equals(step.getFinish())
                    || "final_answer".equals(normalizedAction)
                    || ACTION_FINISH.equals(normalizedAction);

            if (finishFlag) {
                log.debug("=== [Agent Loop] 模型判定完成，退出循环 ===");

                String finalObservation = step.getActionInput() != null ? step.getActionInput() : "";
                stepResults.add(new StepResult(
                        step.getId(),
                        normalizedAction,
                        step.getThought(),
                        finalObservation
                ));
                break;
            }

            // 真正执行工具调用
            String observation = executeAction(chatId, step);

            log.debug("=== [Agent Loop] Step {} Observation ===\n{}",
                    step.getId(), observation);

            stepResults.add(new StepResult(
                    step.getId(),
                    normalizedAction,
                    step.getThought(),
                    observation
            ));

            currentStepId++;
        }

        // 如果因为达到最大步数被动终止，给用户一个系统提示
        if (currentStepId > maxAgentSteps) {
            log.warn("=== [Agent Loop] 达到最大步数 {}，强制结束 ===", maxAgentSteps);
            stepResults.add(new StepResult(
                    currentStepId,
                    "system_max_steps",
                    "为避免死循环，系统在达到最大步数后自动终止。",
                    "系统提醒：已执行超过 " + maxAgentSteps +
                            " 步规划，为避免死循环已自动结束本次推理。如仍有未解答问题，可重新提问或缩小问题范围。"
            ));
        }

        return stepResults;
    }

    /**
     * 让 LLM 在每一轮基于已有步骤重新规划下一步
     */
    private AgentStep requestNextStep(ChatClient agentClient,
                                      String chatId,
                                      String userQuery,
                                      String globalGoal,
                                      List<StepResult> history,
                                      int nextStepId) {
        try {
            String historyJson = objectMapper.writeValueAsString(history);
            String stepJsonRaw = agentClient.prompt()
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))
                    .user("""
                            用户问题：
                            %s

                            全局目标（globalGoal）：
                            %s

                            已完成的步骤(JSON 数组)：
                            %s

                            你现在处于【行动规划模式】：
                            - 请结合历史 Observation，决定下一步最优行动；
                            - 当需要继续调用能力时，请将 action 设置为以下**小写字符串**之一：
                              "chat"        - 普通对话（不调用外部工具）
                              "rag"         - 内部知识库 / 文档检索
                              "web_search"  - 互联网实时搜索
                              "mcp"         - 综合 MCP 工具（例如自动选择 12306 / 高德）
                              "mcp_12306"   - 专门进行火车票查询 / 车站代码查询等
                              "mcp_amap"    - 专门进行高德地图地点 / 路线 / 天气查询
                              "tool"        - 内部其他工具服务

                            - 如果你认为可以结束本轮任务，请将 action 设为 "final_answer" 或 "finish"：
                              * 同时将 finish 设为 true；
                              * 在 actionInput 中用中文概述最终回答要点（面向用户）。

                            - 永远使用小写 action（例如 "web_search"，不要用 "WEB_SEARCH"）。

                            输出要求：
                            - 严格输出一个合法 JSON（不要包含额外文字或代码块标记）；
                            - JSON Schema 形如：
                              {
                                "id": %d,
                                "thought": "本轮的思考过程（中文）",
                                "action": "chat | rag | web_search | mcp | mcp_12306 | mcp_amap | tool | final_answer | finish",
                                "actionInput": "给该 action 的中文指令；若 action 为 final_answer/finish，则填入最终总结要点",
                                "finish": true 或 false
                              }
                            """.formatted(userQuery, globalGoal, historyJson, nextStepId))
                    .call()
                    .content();

            log.debug("=== [Agent Loop] NEXT STEP (raw json) ===\n{}", stepJsonRaw);

            String stepJson = extractFirstJsonObject(stepJsonRaw);
            AgentStep step = objectMapper.readValue(stepJson, AgentStep.class);

            if (step.getId() == 0) {
                step.setId(nextStepId);
            }
            return step;
        } catch (Exception e) {
            log.error("生成第 {} 步行动计划失败", nextStepId, e);
            return null;
        }
    }

    /**
     * 执行模型给出的 action，返回 observation
     */
    private String executeAction(String chatId, AgentStep step) {
        String action = normalizeAction(step.getAction());
        String input = step.getActionInput();

        String inputPreview = input;
        if (inputPreview != null && inputPreview.length() > 200) {
            inputPreview = inputPreview.substring(0, 200) + "...";
        }

        log.debug("=== [Agent Loop] 执行 Step {}: action={}, inputPreview={} ===",
                step.getId(), action, inputPreview);

        String observation;

        try {
            switch (action) {
                // MCP 相关（包含老 action 名兼容）
                case "mcp":
                case "mcp_12306":
                case "mcp_amap":
                    observation = collectText(
                            mcpService.mcpChat(chatId, input),
                            "MCP"
                    );
                    break;

                // RAG 能力
                case "rag":
                    observation = collectText(
                            ragService.ragChat(chatId, input),
                            "RAG"
                    );
                    break;

                // Web Search 能力
                case "web_search":
                    observation = collectWebSearch(
                            webSearchService.chat(chatId, input),
                            "WEB_SEARCH"
                    );
                    break;

                // 工具服务
                case "tool":
                    observation = collectText(
                            toolService.toolCall(chatId, input),
                            "TOOL"
                    );
                    break;

                // 普通对话
                case "chat":
                    observation = collectText(
                            chatService.chat(chatId, input),
                            "CHAT"
                    );
                    break;

                // 模型已在 actionInput 中给出了最终回答
                case "final_answer":
                case "finish":
                    observation = input != null ? input : "";
                    break;

                // 未知 action：降级为普通对话，让模型直接回答
                default:
                    observation = collectText(
                            chatService.chat(
                                    chatId,
                                    """
                                    【系统提醒】上一轮规划给出了未知 action="%s"。
                                    请忽略该未知 action，直接基于当前对话历史与用户需求，用中文给出尽可能完整的回答。
                                    """.formatted(action)
                            ),
                            "FALLBACK_CHAT"
                    );
                    break;
            }
        } catch (Exception e) {
            log.error("执行 action={} 时发生异常", action, e);
            observation = "【系统内部错误：调用 " + action + " 能力失败，请稍后重试或改用普通对话模式。】";
        }

        return observation;
    }

    // ========================================================================
    // Step 3：最终回答阶段（流式）
    // ========================================================================

    /**
     * 最终回答（流式版）：返回 Flux<String>，供 SSE / stream-http 使用
     */
    private Flux<String> runFinalAnswer(String userQuery,
                                        AgentPlan plan,
                                        List<StepResult> stepResults) {
        try {
            String stepResultsJson = objectMapper.writeValueAsString(stepResults);

            ChatClient answerClient = ChatClient.builder(this.chatModel)
                    .defaultSystem("""
                            你是一个中文旅行助手。
                            目标：基于智能体的执行过程，为用户生成结构化、易读的中文总结。
                            要求：
                            - 使用清晰的小标题和条目；
                            - 概括每一步做了什么：思考 / 调用的服务 / 关键结论；
                            - 适当合并信息，避免机械罗列；
                            - 最后给出简要总结和出行建议。
                            """)
                    .build();

            // ★ 使用流式接口
            return answerClient.prompt()
                    .user("""
                            用户原始问题：
                            %s

                            你的全局目标(globalGoal)：
                            %s

                            以下是智能体每一步的 Thought + Action + Observation（JSON 数组）：
                            %s

                            你现在处于【最终回答模式】：
                            请基于以上内容，用中文给用户输出最终结果：
                            - 不要输出任何 JSON；
                            - 使用小标题 + 条目格式；
                            - 适当合并信息，避免逐字复述所有 Observation；
                            - 最后给出一个简要总结和出行建议。
                            """.formatted(userQuery, plan.getGlobalGoal(), stepResultsJson))
                    .stream()   // 启用流式
                    .content(); // 拿到 Flux<String>
        } catch (Exception e) {
            log.error("生成最终回答(流式)失败", e);
            return Flux.just("【系统内部错误：生成最终回答失败，请稍后重试或改用普通对话模式。】");
        }
    }

    // ========================================================================
    // 工具函数
    // ========================================================================

    /**
     * 将 Flux<String> 收敛成一个 String，带 30s 超时 & 统一错误信息
     * （仍用于执行 MCP / RAG / WebSearch 等工具的同步封装）
     */
    private String collectText(Flux<String> flux, String abilityName) {
        try {
            List<String> chunks = flux.collectList().block(Duration.ofSeconds(30));
            if (chunks == null || chunks.isEmpty()) {
                return "";
            }
            return String.join("", chunks);
        } catch (Exception e) {
            log.error("调用能力 {} 失败", abilityName, e);
            return "【系统内部错误：调用 " + abilityName + " 能力失败，请稍后重试。】";
        }
    }

    /**
     * 将 WebSearchService 返回的 Flux<ChatResponseDTO> 收敛成一个 String
     */
    private String collectWebSearch(Flux<ChatResponseDTO> flux, String abilityName) {
        try {
            var list = flux.collectList().block(Duration.ofSeconds(30));
            if (list == null || list.isEmpty()) {
                return "";
            }
            return list.stream()
                    .map(ChatResponseDTO::response)
                    .collect(Collectors.joining("\n"));
        } catch (Exception e) {
            log.error("调用 {} 能力失败", abilityName, e);
            return "【系统内部错误：调用 " + abilityName + " 能力失败，请稍后重试。】";
        }
    }

    /**
     * 将 action 标准化为小写，便于统一匹配
     */
    private String normalizeAction(String action) {
        if (action == null) {
            return "";
        }
        return action.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 从模型输出中提取第一个 {...} JSON 对象，增强对“乱输出”的容错
     */
    private String extractFirstJsonObject(String raw) {
        if (raw == null) {
            return null;
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1);
        }
        return raw;
    }

}
