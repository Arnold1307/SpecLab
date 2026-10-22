package de.acme.speclab.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.domain.KnowledgeStatus;
import de.acme.speclab.knowledge.infrastructure.KnowledgeSourceRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnowledgeServiceTest {

    static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    KnowledgeSourceRepository repo;
    KnowledgeService service;

    @BeforeEach
    void setUp() {
        repo = mock(KnowledgeSourceRepository.class);
        when(repo.save(any(KnowledgeSource.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new KnowledgeService(repo);
    }

    @Test
    void rejectsBlankTitleAndBlankContent() {
        assertThatThrownBy(() -> service.addText(PROJECT, "  ", "Text", "re-lena"))
                .isInstanceOf(KnowledgeInputException.class);
        assertThatThrownBy(() -> service.addText(PROJECT, "Titel", "   \n ", "re-lena"))
                .isInstanceOf(KnowledgeInputException.class);
    }

    @Test
    void rejectsFilesThatAreNotMarkdownOrText() {
        assertThatThrownBy(() -> service.addFile(PROJECT, "bericht.pdf", new byte[]{1, 2}, "re-lena"))
                .isInstanceOf(KnowledgeInputException.class);
    }

    @Test
    void rejectsFilesLargerThan200Kb() {
        byte[] big = new byte[KnowledgeService.MAX_BYTES + 1];
        java.util.Arrays.fill(big, (byte) 'a');
        assertThatThrownBy(() -> service.addFile(PROJECT, "gross.md", big, "re-lena"))
                .isInstanceOf(KnowledgeInputException.class);
    }

    @Test
    void rejectsFilesThatAreNotValidUtf8() {
        byte[] broken = {(byte) 0xC3, (byte) 0x28};
        assertThatThrownBy(() -> service.addFile(PROJECT, "kaputt.txt", broken, "re-lena"))
                .isInstanceOf(KnowledgeInputException.class);
    }

    @Test
    void storesMarkdownFileWithTitleFromFileName() {
        KnowledgeSource saved = service.addFile(PROJECT, "regeln.md",
                "# Regeln".getBytes(StandardCharsets.UTF_8), "re-lena");

        assertThat(saved.getKind()).isEqualTo(KnowledgeKind.FILE);
        assertThat(saved.getTitle()).isEqualTo("regeln");
        assertThat(saved.getFileName()).isEqualTo("regeln.md");
        assertThat(saved.getContent()).isEqualTo("# Regeln");
        assertThat(saved.getStatus()).isEqualTo(KnowledgeStatus.ACCEPTED);
    }

    @Test
    void proposeCreatesItemWithProposedStatus() {
        KnowledgeSource p = service.propose(PROJECT, "Standard Java", KnowledgeKind.STANDARD, "var verwenden", "dev-tom");
        assertThat(p.getStatus()).isEqualTo(KnowledgeStatus.PROPOSED);
        assertThat(p.getKind()).isEqualTo(KnowledgeKind.STANDARD);
        assertThat(p.getTitle()).isEqualTo("Standard Java");
    }

    @Test
    void acceptProposalChangesStatusToAccepted() {
        UUID sid = UUID.randomUUID();
        KnowledgeSource source = new KnowledgeSource(PROJECT, "Alt", KnowledgeKind.GLOSSARY, null, "Text", "dev-tom", KnowledgeStatus.PROPOSED);
        when(repo.findByIdAndProjectId(sid, PROJECT)).thenReturn(Optional.of(source));

        KnowledgeSource accepted = service.acceptProposal(PROJECT, sid, "Neu", "Neuer Text");
        assertThat(accepted.getStatus()).isEqualTo(KnowledgeStatus.ACCEPTED);
        assertThat(accepted.getTitle()).isEqualTo("Neu");
        assertThat(accepted.getContent()).isEqualTo("Neuer Text");
    }

    @Test
    void rejectProposalDeletesSource() {
        UUID sid = UUID.randomUUID();
        KnowledgeSource source = new KnowledgeSource(PROJECT, "Alt", KnowledgeKind.DECISION, null, "Text", "dev-tom", KnowledgeStatus.PROPOSED);
        when(repo.findByIdAndProjectId(sid, PROJECT)).thenReturn(Optional.of(source));

        service.rejectProposal(PROJECT, sid);
        verify(repo).delete(source);
    }

    @Test
    void emptyProjectGivesEmptyContext() {
        when(repo.findByProjectIdAndStatusOrderByCreatedAtDesc(PROJECT, KnowledgeStatus.ACCEPTED)).thenReturn(List.of());

        assertThat(service.forProject(PROJECT, 40_000)).isEmpty();
    }

    @Test
    void contextContainsAllSourcesWhenBudgetAllows() {
        when(repo.findByProjectIdAndStatusOrderByCreatedAtDesc(PROJECT, KnowledgeStatus.ACCEPTED)).thenReturn(List.of(
                new KnowledgeSource(PROJECT, "Glossar", KnowledgeKind.TEXT, null, "Order = Bestellung", "re-lena"),
                new KnowledgeSource(PROJECT, "Architektur", KnowledgeKind.FILE, "arch.md", "Schichten", "re-lena")));

        String ctx = service.forProject(PROJECT, 40_000);

        assertThat(ctx).startsWith("<wissensbasis>").endsWith("</wissensbasis>");
        assertThat(ctx).contains("### [TEXT] Glossar", "Order = Bestellung", "### [FILE] Architektur", "Schichten");
        assertThat(ctx).doesNotContain("[gekürzt]");
    }

    @Test
    void contextIsTruncatedToBudget() {
        String longText = "x".repeat(500);
        when(repo.findByProjectIdAndStatusOrderByCreatedAtDesc(PROJECT, KnowledgeStatus.ACCEPTED)).thenReturn(List.of(
                new KnowledgeSource(PROJECT, "Lang", KnowledgeKind.TEXT, null, longText, "re-lena")));

        String ctx = service.forProject(PROJECT, 120);

        String sources = ctx.substring(ctx.indexOf("### [TEXT] Lang"), ctx.indexOf("</wissensbasis>"));
        assertThat(ctx).contains("[gekürzt]");
        assertThat(sources.length()).isLessThanOrEqualTo(120);
    }
}
