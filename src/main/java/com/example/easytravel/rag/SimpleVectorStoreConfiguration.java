package com.example.easytravel.rag;

import java.util.Optional;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.Nullable;

@Configuration
public class SimpleVectorStoreConfiguration {

	@Value("${spring.ai.alibaba.playground.bailian.enable:false}")
	private Boolean enable;

	/**
	 * 1) 内存向量库（本地调试用；不持久化）
	 */
	@Bean("simpleVectorStore")
	public VectorStore simpleVectorStore(
			@Qualifier("dashscopeEmbeddingModel") EmbeddingModel embeddingModel) {
		return SimpleVectorStore.builder(embeddingModel).build();
	}

	@Bean
	public VectorStoreDelegate vectorStoreDelegate(
			@Qualifier("simpleVectorStore") VectorStore simpleVectorStore,
			@Qualifier("pgVectorStore") VectorStore pgVectorStore,
			@Qualifier("analyticdbVectorStore") @Nullable VectorStore analyticdbVectorStore
	) {
		return new VectorStoreDelegate(simpleVectorStore, pgVectorStore, analyticdbVectorStore);
	}

	/**
	 * 3) 启动时灌库：不启用“百炼知识库”时，将 markdown 切块写入“当前选中的向量库”
	 */
	@Bean
	CommandLineRunner ingestTermOfServiceToVectorStore(VectorStoreDelegate vectorStoreDelegate) {
		return args -> {
			if (!enable) {
				String type = Optional.ofNullable(System.getenv("VECTOR_STORE_TYPE"))
						.map(String::trim)
						.filter(s -> !s.isEmpty())
						.orElse("pg"); // 默认用 PostgreSQL

				VectorStore store = vectorStoreDelegate.getVectorStore(type);
				new VectorStoreInitializer().init(store);
			}
		};
	}
}
