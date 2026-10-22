package de.acme.speclab.retro.domain;

import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@Table(name = "retro_finding")
public class RetroFinding {
    @Id
    private UUID id;

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Convert(converter = JsonListConverter.class)
    @ColumnTransformer(write = "?::jsonb")
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> refs;

    @Column(name = "proposal_kind", length = 16)
    private String proposalKind;

    @Column(name = "proposal_title", length = 200)
    private String proposalTitle;

    @Column(name = "proposal_text", columnDefinition = "text")
    private String proposalText;

    @Column(name = "knowledge_id")
    private UUID knowledgeId;

    @Column(name = "proposal_reused", nullable = false)
    private boolean proposalReused;

    protected RetroFinding() {}

    public RetroFinding(int seq, String text, List<String> refs) {
        this.id = UUID.randomUUID();
        this.seq = seq;
        this.text = text;
        this.refs = refs;
    }

    public void attachProposal(String kind, String title, String proposalText, UUID knowledgeId, boolean reused) {
        this.proposalKind = kind;
        this.proposalTitle = title;
        this.proposalText = proposalText;
        this.knowledgeId = knowledgeId;
        this.proposalReused = reused;
    }

    public UUID getId() { return id; }
    public int getSeq() { return seq; }
    public String getText() { return text; }
    public List<String> getRefs() { return refs; }
    public String getProposalKind() { return proposalKind; }
    public String getProposalTitle() { return proposalTitle; }
    public String getProposalText() { return proposalText; }
    public UUID getKnowledgeId() { return knowledgeId; }
    public boolean isProposalReused() { return proposalReused; }
}
