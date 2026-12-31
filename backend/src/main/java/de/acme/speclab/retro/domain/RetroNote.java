package de.acme.speclab.retro.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "retro_note")
public class RetroNote {
    @Id
    private UUID id;

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Column(length = 500)
    private String source;

    protected RetroNote() {}

    public RetroNote(int seq, String text, String source) {
        this.id = UUID.randomUUID();
        this.seq = seq;
        this.text = text;
        this.source = source;
    }

    public UUID getId() { return id; }
    public int getSeq() { return seq; }
    public String getText() { return text; }
    public String getSource() { return source; }
}
