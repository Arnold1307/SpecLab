package de.acme.speclab.overview.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.overview.application.BoardService;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class BoardController {
    private final BoardService board;
    private final WorkItemAccessService access;

    BoardController(BoardService board, WorkItemAccessService access) {
        this.board = board;
        this.access = access;
    }

    /** Board eines Projekts; ohne projectId alle Projekte der Person. */
    @GetMapping("/api/board")
    Dtos.BoardView board(@RequestParam(defaultValue = "ALL") String filter,
                         @RequestParam(required = false) UUID projectId) {
        return board.board(filter, access.visibleItems(projectId));
    }
}
