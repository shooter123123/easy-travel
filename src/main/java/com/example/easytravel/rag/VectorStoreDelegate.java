package com.example.easytravel.rag;

import org.springframework.ai.vectorstore.VectorStore;

import java.util.Objects;

public class VectorStoreDelegate {

	private final VectorStore memoryVectorStore;
	private final VectorStore pgVectorStore;
	private final VectorStore analyticdbVectorStore; // 可为 null

	public VectorStoreDelegate(VectorStore memoryVectorStore,
							   VectorStore pgVectorStore,
							   VectorStore analyticdbVectorStore) {
		this.memoryVectorStore = memoryVectorStore;
		this.pgVectorStore = pgVectorStore;
		this.analyticdbVectorStore = analyticdbVectorStore;
	}

	/**
	 * @param type "pg" / "memory" / "analyticdb"
	 * @return 选中的 VectorStore；若类型未知或 analyticdb 不存在，则回退到 pg，再退到 memory
	 */
	public VectorStore getVectorStore(String type) {
		if (Objects.equals(type, "memory")) {
			return memoryVectorStore;
		}
		if (Objects.equals(type, "analyticdb") && analyticdbVectorStore != null) {
			return analyticdbVectorStore;
		}
		// 默认优先 pg
		if (pgVectorStore != null) {
			return pgVectorStore;
		}
		// 最后兜底 memory
		return memoryVectorStore;
	}
}
