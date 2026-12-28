package com.learning.supportagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;

/** Checks which text reaches the model. The model is a fake. */
class TextEmbedderTests {

    private final EmbeddingModel model = mock(EmbeddingModel.class);
    private final TextEmbedder embedder = new TextEmbedder(model);

    @Test
    void marksDocumentsAndQueriesDifferently() {
        Embedding document = Embedding.from(new float[] {1, 0});
        Embedding query = Embedding.from(new float[] {0, 1});
        when(model.embed("search_document: Error 502")).thenReturn(Response.from(document));
        when(model.embed("search_query: Error 502")).thenReturn(Response.from(query));

        assertThat(embedder.embedDocument("Error 502")).isEqualTo(document);
        assertThat(embedder.embedQuery("Error 502")).isEqualTo(query);
    }
}
