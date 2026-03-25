package com.example.easytravel.advisor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;

import java.util.HashMap;
import java.util.Map;

public class FinalPromptTapAdvisor implements BaseAdvisor {

  private static final Logger log = LoggerFactory.getLogger(FinalPromptTapAdvisor.class);

  @Override
  public int getOrder() { return 100; } // 放在 RAG 之后执行

  @Override
  public ChatClientRequest before(ChatClientRequest req, AdvisorChain chain) {
    var prompt = req.prompt();

    var system = prompt.getInstructions().stream()
            .filter(m -> "SYSTEM".equals(m.getMessageType().name()))
            .findFirst()
            .map(m -> m.getText())
            .orElse("<no-system>");

    var user = prompt.getUserMessage() != null ? prompt.getUserMessage().getText() : "<no-user>";

    log.debug("=== FINAL SYSTEM PROMPT ===\n{}\n", system);
    log.debug("=== FINAL USER PROMPT ===\n{}\n", user);

    // 如果你还想把它们塞进 context，需整体重建 context：
    Map<String, Object> ctx = new HashMap<>(req.context() == null ? Map.of() : req.context());
    ctx.put("final_system_prompt", system);
    ctx.put("final_user_prompt", user);

    return req.mutate()
            .context(ctx)   // 注意：这里是整包替换
            .build();
  }

  @Override
  public ChatClientResponse after(ChatClientResponse resp, AdvisorChain chain) {
    return resp;
  }
}
