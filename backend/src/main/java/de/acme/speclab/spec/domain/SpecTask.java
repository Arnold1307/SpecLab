package de.acme.speclab.spec.domain;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "spec_task")
public class SpecTask {
    @Id private UUID id = UUID.randomUUID();
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "spec_version_id") private SpecVersion specVersion;
    private int seq;
    private String text;
    private boolean done;
    @Version private long version;

    protected SpecTask() {}
    SpecTask(SpecVersion v, int seq, String text) { this.specVersion = v; this.seq = seq; this.text = text; }

    public void update(String text, boolean done) { this.text = text; this.done = done; }
    public void setDone(boolean done) { this.done = done; }
    public UUID getId() { return id; }
    public int getSeq() { return seq; }
    public String getText() { return text; }
    public boolean isDone() { return done; }
}
