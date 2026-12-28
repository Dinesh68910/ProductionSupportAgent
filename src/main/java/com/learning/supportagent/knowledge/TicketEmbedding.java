package com.learning.supportagent.knowledge;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The embedding of one solved ticket. Each object is one row of the {@code ticket_embeddings} table. */
@Entity
@Table(name = "ticket_embeddings")
public class TicketEmbedding {

    /** The id of the ticket is also the id of its embedding. */
    @Id
    private Long ticketId;

    private String model;

    /** Hibernate saves this array in a {@code real[]} column. */
    private float[] embedding;

    /** Only for JPA, which creates an empty object and then fills it from the row. */
    protected TicketEmbedding() {
    }

    /**
     * Creates an embedding that is not saved yet.
     *
     * @param model     name of the model that made the numbers
     * @param embedding the numbers
     */
    TicketEmbedding(Long ticketId, String model, float[] embedding) {
        this.ticketId = ticketId;
        this.model = model;
        this.embedding = embedding;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public String getModel() {
        return model;
    }

    public float[] getEmbedding() {
        return embedding;
    }
}
