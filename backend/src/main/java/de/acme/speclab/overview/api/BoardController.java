package de.acme.speclab.overview.api;

import de.acme.speclab.overview.application.BoardService;
import org.springframework.web.bind.annotation.*;

@RestController
class BoardController {
    private final BoardService board;

    BoardController(BoardService board) {
        this.board = board;
    }

    @GetMapping("/api/board")
    Dtos.BoardView board(@RequestParam(defaultValue = "ALL") String filter) {
        return board.board(filter);
    }
}
