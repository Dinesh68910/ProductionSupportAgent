package com.learning.supportagent.knowledge;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

/**
 * Turns text into an embedding: a list of 768 numbers that stands for its meaning. Texts with a similar
 * meaning get similar numbers.
 *
 * <p>The model {@code nomic-embed-text} was trained with a word in front of each text that says what the
 * text is for. The two methods add it, so nobody can forget it. Another model may need other words.
 */
@Component
public class TextEmbedder {

    private final EmbeddingModel model;

    public TextEmbedder(EmbeddingModel model) {
        this.model = model;
    }

    /**
     * Embeds a text that will be saved and found later, such as a solved ticket. The model reads only
     * about the first 2000 tokens.
     *
     * @throws RuntimeException if Ollama is off or the answer takes too long
     */
    public Embedding embedDocument(String text) {
        return model.embed("search_document: " + text).content();
    }

    /**
     * Embeds a text that we search with, such as a new ticket.
     *
     * @throws RuntimeException if Ollama is off or the answer takes too long
     */
    public Embedding embedQuery(String text) {
        return model.embed("search_query: " + text).content();
    }
}
