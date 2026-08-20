package com.skala.springai.lab3;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/**
 * Day 2 에서 가져온 인제스트 — 읽기 → 분할 → 메타데이터 → 저장.
 *
 * <p>출처·버전은 이 시점에만 넣을 수 있다. 나중에는 못 넣는다.
 */
@Service
public class Lab3IngestService {

    private static final Logger log = LoggerFactory.getLogger(Lab3IngestService.class);

    private final VectorStore vectorStore;
    private final Lab3Properties props;

    @Value("classpath:lab3-docs/*.md")
    private Resource[] docs;

    public Lab3IngestService(VectorStore vectorStore, Lab3Properties props) {
        this.vectorStore = vectorStore;
        this.props = props;
    }

    public List<IngestResult> ingestAll(String version) {
        List<IngestResult> results = new ArrayList<>();
        for (Resource doc : this.docs) {
            results.add(ingest(doc, sourceNameOf(doc), version));
        }
        return results;
    }

    public IngestResult ingest(Resource doc, String source, String version) {
        // ① 읽기 — .md 한 개가 Document 한 개가 된다
        var reader = new TextReader(doc);
        reader.getCustomMetadata().put("version", version);

        List<Document> read = reader.get();

        // ② 메타데이터 확정
        //    주의: TextReader 는 get() 안에서 source 를 '파일 경로'로 덮어쓴다.
        //    customMetadata 에 넣어도 무시되므로 읽은 뒤에 다시 박는다.
        read.forEach(d -> d.getMetadata().put("source", source));

        // ③ 분할 — 토큰 기준
        var splitter = TokenTextSplitter.builder()
                .withChunkSize(props.chunkSize())
                .withMinChunkSizeChars(props.minChunkSizeChars())
                .build();
        List<Document> chunks = splitter.apply(read);

        // ④ 재색인 — 같은 출처를 먼저 지운다. 안 지우면 같은 청크가 쌓인다
        vectorStore.delete(new FilterExpressionBuilder().eq("source", source).build());
        // ⑤ 저장 — 이 시점에 임베딩 API 가 호출된다
        vectorStore.add(chunks);

        log.info("인제스트 완료: source={} version={} chunks={}", source, version, chunks.size());
        return new IngestResult(source, chunks.size());
    }

    /** return-policy.md → return-policy */
    private String sourceNameOf(Resource doc) {
        String filename = doc.getFilename();
        return (filename == null) ? "unknown" : filename.replaceFirst("\\.md$", "");
    }
}
