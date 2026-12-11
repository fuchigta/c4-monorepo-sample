package trial.app;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import tools.jackson.databind.JsonNode;
import trial.app.wire.WireSchemas;
import trial.出張.出張申請;
import trial.出張.提出済み;

/**
 * Web フロントエンドが使う、保存つきのエンドポイント（このモノレポで追加）。
 * 申請本体の形は souther-trial のワイヤ形式そのままで、{@code {"id":…,"request":…}} で包むだけにしている。
 * 仕様: docs/wiki/api-spec.md
 */
@RestController
@RequestMapping(path = "/travel-requests", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "travel-requests", description = "保存つきの出張申請（Web フロントエンド用）")
class TravelRequestResourceController {

    private final TravelWorkflow workflow;
    private final TravelRequestStore store;
    private final ApprovalRequestNotifier notifier;

    TravelRequestResourceController(TravelWorkflow workflow, TravelRequestStore store, ApprovalRequestNotifier notifier) {
        this.workflow = workflow;
        this.store = store;
        this.notifier = notifier;
    }

    @GetMapping
    @Operation(operationId = "listTravelRequests", summary = "保存された申請の一覧（提出順）")
    @ApiResponse(responseCode = "200", content = @Content(array = @ArraySchema(schema = @Schema(implementation = WireSchemas.StoredTravelRequest.class))))
    List<Object> list() {
        return store.list().stream().map(TravelRequestResourceController::stored).toList();
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getTravelRequest", summary = "申請を 1 件取得する")
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = WireSchemas.StoredTravelRequest.class)))
    @ApiResponse(responseCode = "404", content = @Content(schema = @Schema(implementation = WireSchemas.NotFound.class)))
    ResponseEntity<Object> get(@PathVariable String id) {
        return store.find(id)
                .<ResponseEntity<Object>>map(e -> ResponseEntity.ok(stored(e)))
                .orElseGet(() -> notFound(id));
    }

    @PostMapping
    @Operation(operationId = "createTravelRequest", summary = "下書きを提出して保存する。成功すると承認者へ通知する",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = WireSchemas.Draft.class))))
    @ApiResponse(responseCode = "201", content = @Content(schema = @Schema(implementation = WireSchemas.StoredTravelRequest.class)))
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(implementation = WireSchemas.InvalidInput.class)))
    @ApiResponse(responseCode = "422", content = @Content(schema = @Schema(implementation = WireSchemas.JustificationRequired.class)))
    ResponseEntity<Object> create(@RequestBody JsonNode wireDraft) {
        TravelWorkflow.Outcome outcome = workflow.submit(wireDraft);
        if (outcome.state().isEmpty()) {
            return ResponseEntity.status(outcome.status()).body(outcome.wireBody());
        }
        出張申請 申請 = outcome.state().get();
        String id = store.add(申請);
        if (申請 instanceof 提出済み 提出) {
            notifier.approvalRequested(id, 提出);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id, "request", outcome.wireBody()));
    }

    @PostMapping("/{id}/review")
    @Operation(operationId = "reviewTravelRequest", summary = "保存された提出済みの申請を審査する",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = WireSchemas.Decision.class))))
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = WireSchemas.StoredTravelRequest.class)))
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(implementation = WireSchemas.InvalidInput.class)))
    @ApiResponse(responseCode = "403", content = @Content(schema = @Schema(implementation = WireSchemas.NotAuthorized.class)))
    @ApiResponse(responseCode = "404", content = @Content(schema = @Schema(implementation = WireSchemas.NotFound.class)))
    @ApiResponse(responseCode = "409", content = @Content(schema = @Schema(implementation = WireSchemas.AlreadyReviewed.class)))
    @ApiResponse(responseCode = "422", content = @Content(schema = @Schema(implementation = WireSchemas.UnknownEmployee.class)))
    ResponseEntity<Object> review(@PathVariable String id, @RequestBody JsonNode wireDecision) {
        var entry = store.find(id);
        if (entry.isEmpty()) {
            return notFound(id);
        }
        if (!(entry.get().申請() instanceof 提出済み 提出)) {
            return alreadyReviewed(entry.get());
        }
        TravelWorkflow.Outcome outcome = workflow.review(提出, wireDecision);
        if (outcome.state().isEmpty()) {
            return ResponseEntity.status(outcome.status()).body(outcome.wireBody());
        }
        if (!store.replace(id, 提出, outcome.state().get())) {
            // 同時に別の審査が先に成立した
            return alreadyReviewed(store.find(id).orElseThrow());
        }
        return ResponseEntity.ok(Map.of("id", id, "request", outcome.wireBody()));
    }

    private static Object stored(TravelRequestStore.Entry e) {
        return Map.of("id", e.id(), "request", TravelWorkflow.toWire(e.申請()));
    }

    private static ResponseEntity<Object> notFound(String id) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("type", "NotFound", "id", id));
    }

    private static ResponseEntity<Object> alreadyReviewed(TravelRequestStore.Entry current) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("type", "AlreadyReviewed", "current", stored(current)));
    }
}
