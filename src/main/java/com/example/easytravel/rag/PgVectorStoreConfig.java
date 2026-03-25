package com.example.easytravel.rag;

import javax.sql.DataSource;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class PgVectorStoreConfig {

    @Value("${rag.pg.schema:public}")     // 如果你建了 rag schema，则填 rag
    private String pgSchema;

    @Value("${rag.pg.table:vector_store}") // 默认为 vector_store
    private String pgTable;

    @Value("${rag.pg.dimension:1024}")
    private int pgDimension;

    @Bean("pgDataSource")
    public DataSource pgDataSource(
            @Value("${spring.datasource-pg.url}") String url,
            @Value("${spring.datasource-pg.username}") String username,
            @Value("${spring.datasource-pg.password}") String password,
            @Value("${spring.datasource-pg.driver-class-name}") String driverClassName
    ) {
        return DataSourceBuilder.create()
                .url(url)
                .username(username)
                .password(password)
                .driverClassName(driverClassName)
                .build();
    }

    @Bean("pgJdbcTemplate")
    public JdbcTemplate pgJdbcTemplate(@Qualifier("pgDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean("pgVectorStore")
    public VectorStore pgVectorStore(
            @Qualifier("pgJdbcTemplate") JdbcTemplate jdbcTemplate,
            @Qualifier("dashscopeEmbeddingModel") EmbeddingModel embeddingModel
    ) {
        return PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .schemaName(pgSchema)
                .vectorTableName(pgTable)
                .dimensions(pgDimension)
                // 可选优化项（按需开启）
                // .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                // .indexType(PgVectorStore.PgIndexType.HNSW)
                // .initializeSchema(true)        // 首次启动自动建表
                // .removeExistingVectorStoreTable(false)
                .build();
    }
}
