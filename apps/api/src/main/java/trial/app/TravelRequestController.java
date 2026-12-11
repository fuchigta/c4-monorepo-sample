package trial.app;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import tools.jackson.databind.JsonNode;
import trial.app.wire.WireSchemas;

/**
 * souther-trial から引き継いだ stateless なエンドポイント（/submit・/review）。保存はしない。
 * 本文の形（英語ワイヤ）は souther-trial の現行形のまま。処理は {@link TravelWorkflow} に寄せた。
 */
@RestController
@RequestMapping(path = "/travel-requests", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "stateless", description = "souther-trial と同じ、保存しない評価用エンドポイント")
class TravelRequestController {

    private final TravelWorkflow workflow;

    TravelRequestController(TravelWorkflow workflow) {
        this.workflow = workflow;
    }

    @PostMapping("/submit")
    @Operation(operationId = "submitDraft", summary = "下書きを提出する（保存しない）",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = WireSchemas.Draft.class))))
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = WireSchemas.Submitted.class)))
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(implementation = WireSchemas.InvalidInput.class)))
    @ApiResponse(responseCode = "422", content = @Content(schema = @Schema(implementation = WireSchemas.JustificationRequired.class)))
    ResponseEntity<Object> submit(@RequestBody JsonNode wireBody) {
        return respond(workflow.submit(wireBody));
    }

    @PostMapping("/review")
    @Operation(operationId = "reviewSubmitted", summary = "提出済みの申請を審査する（保存しない）",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = WireSchemas.ReviewBody.class))))
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(oneOf = {WireSchemas.Approved.class, WireSchemas.Rejected.class})))
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(implementation = WireSchemas.InvalidInput.class)))
    @ApiResponse(responseCode = "403", content = @Content(schema = @Schema(implementation = WireSchemas.NotAuthorized.class)))
    @ApiResponse(responseCode = "422", content = @Content(schema = @Schema(implementation = WireSchemas.UnknownEmployee.class)))
    ResponseEntity<Object> review(@RequestBody JsonNode wireBody) {
        return respond(workflow.review(wireBody));
    }

    private static ResponseEntity<Object> respond(TravelWorkflow.Outcome outcome) {
        return ResponseEntity.status(outcome.status()).body(outcome.wireBody());
    }
}
