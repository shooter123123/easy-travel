package com.example.easytravel.service.impl;

import com.example.easytravel.advisor.FinalPromptTapAdvisor;
import com.example.easytravel.advisor.ReasoningContentAdvisor;
import com.example.easytravel.dto.ChatResponseDTO;
import com.example.easytravel.modulerag.core.TavilySearchEngine;
import com.example.easytravel.modulerag.data.TavilyDataClean;
import com.example.easytravel.modulerag.join.ConcatenationDocumentJoiner;
import com.example.easytravel.modulerag.prompt.CustomContextQueryAugmenter;
import com.example.easytravel.modulerag.retriever.WebSearchRetriever;
import com.example.easytravel.service.WebSearchService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.preretrieval.query.expansion.QueryExpander;
import org.springframework.ai.rag.preretrieval.query.transformation.QueryTransformer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;


@Service
public class TavilyWebSearchServiceImpl implements WebSearchService {

    private final WebSearchRetriever webSearchRetriever;
    private final ChatClient chatClient;
    private final SimpleLoggerAdvisor simpleLoggerAdvisor;
    private final QueryExpander queryExpander;  ///查询扩展
    private final QueryTransformer queryTransformer;  //查询改写
    private final PromptTemplate queryArgumentPromptTemplate;
    private final ReasoningContentAdvisor reasoningContentAdvisor;

    public TavilyWebSearchServiceImpl(
            TavilySearchEngine searchEngine,
            TavilyDataClean dataClean,
            QueryExpander queryExpander,
            QueryTransformer queryTransformer,
            SimpleLoggerAdvisor simpleLoggerAdvisor,
            @Qualifier("dashscopeChatModel") ChatModel chatModel,
            @Qualifier("queryArgumentPromptTemplate") PromptTemplate queryArgumentPromptTemplate,
            @Qualifier("systemPromptTemplate") PromptTemplate systemPromptTemplate
    ) {
        this.reasoningContentAdvisor = new ReasoningContentAdvisor(1);
        this.webSearchRetriever = WebSearchRetriever.builder()
                .searchEngine(searchEngine)   // 只保留了 search(String) 也没问题
                .dataClean(dataClean)         // 使用你写的 TavilyDataClean
                .maxResults(4)                // 数量控制交给 Retriever/DataClean
                .build();

        // 2) 构造 ChatClient
        this.chatClient = ChatClient.builder(chatModel)
                .defaultSystem(systemPromptTemplate.getTemplate())
                .build();

        this.simpleLoggerAdvisor = simpleLoggerAdvisor;
        this.queryExpander = queryExpander;
        this.queryTransformer = queryTransformer;
        this.queryArgumentPromptTemplate = queryArgumentPromptTemplate;
    }

    @Override
    public Flux<ChatResponseDTO> chat(String chatId, String prompt) {

        return chatClient.prompt()
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, chatId))
                .advisors(
                        createRetrievalAugmentationAdvisor(),
                        reasoningContentAdvisor,
                        new FinalPromptTapAdvisor(),
                        simpleLoggerAdvisor
                ).user(prompt)
                .stream().chatResponse().map(chatResponse
                        -> new ChatResponseDTO(chatResponse.getResult().getOutput().getText())
                );
    }

    /**
     * 具体链路
     * 你在 createRetrievalAugmentationAdvisor() 里配置了：
     * .queryTransformers(queryTransformer)（重写）
     * .queryExpander(queryExpander)（扩写多条）
     * .documentRetriever(webSearchRetriever)（检索）
     * .documentJoiner(new ConcatenationDocumentJoiner())（你这段 Joiner）
     * RAG 顾问在执行时会：
     * 先把原始用户问题经过 Transformer → 生成 1 条重写后的 Query；
     * 再经过 Expander → 生成 N 条等价问法的 Query；
     * 对每一条 Query 调用你的 WebSearchRetriever.retrieve(query)，拿到一个 List<Document>。
     * 由于框架可以支持多个检索器/多批次结果，它会把每条 Query 的若干批结果包成 List<List<Document>>（你只有一个检索器时，就是单元素的内层列表）。
     * 把所有 Query 的这些内层列表汇总成：
     * Map<Query, List<List<Document>>> documentsForQuery
     * 然后调用你的 ConcatenationDocumentJoiner.join(documentsForQuery)。
     */
    private RetrievalAugmentationAdvisor createRetrievalAugmentationAdvisor() {

        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(webSearchRetriever)
                .queryTransformers(queryTransformer)
                .queryAugmenter(
                        new CustomContextQueryAugmenter( //把检索到的文档上下文 + 用户问题 → 渲染成一段完整提示词
                                queryArgumentPromptTemplate,
                                null,
                                true)
                ).queryExpander(queryExpander)
                .documentJoiner(new ConcatenationDocumentJoiner())
                .build();
    }
}