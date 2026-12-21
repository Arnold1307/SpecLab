package de.acme.speclab.overview.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.overview.application.BoardService;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class BoardController {
    private final BoardService board;
    private final WorkItemAccessService access;

    private final WorkItems items;

    BoardController(BoardService board, WorkItemAccessService access, WorkItems items) {
        this.board = board;
        this.access = access;
        this.items = items;
    }

    /** Board eines Projekts; ohne projectId alle Projekte der Person. */
    @GetMapping("/api/board")
    Dtos.BoardView board(@RequestParam(defaultValue = "ALL") String filter,
                         @RequestParam(required = false) UUID projectId) {
        // Tickets im Posteingang gehören noch nicht ins Team-Board.
        var triaged = items.triageOpenIds();
        return board.board(filter, access.visibleItems(projectId).stream().filter(w -> !triaged.contains(w.id())).toList());
    }
}
