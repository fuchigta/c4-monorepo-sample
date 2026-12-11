# apps/api — Spring Boot + Souther

souther-trial（fuchigta/souther-trial、2026-12-10 の 5698843 時点）のモデル（`src/main/souther/`）と Spring Boot ラップを流用したもの。
コアドメインの規則は [docs/wiki/business-rules.md](../../docs/wiki/business-rules.md)、API は [docs/wiki/api-spec.md](../../docs/wiki/api-spec.md)。

```sh
. scripts/env.sh                                    # JDK 25 / souther 0.5.0 / Maven 3.9.16 とこの環境のプロキシ設定
mvn package                                         # Souther のコンパイル + テスト（OpenAPI の一致・生成型と schema の全フィールド照合・ワイヤ契約・通知本文）
java -jar target/travel-api-0.1.0-SNAPSHOT.jar      # :18080。notifier は NOTIFIER_BASE_URL（既定 http://localhost:18081）
bash scripts/curl-cases.sh                          # souther-trial と同じ stateless の代表ケース
bash scripts/curl-stored.sh                         # 保存つきエンドポイントの代表ケース
mvn test -Dopenapi.update=true                      # openapi.json を更新（その後 apps/web で pnpm gen:api）
```

- OpenAPI: `/v3/api-docs`、Swagger UI: `/swagger-ui.html`、コミット済みの写し: `openapi.json`
- souther-trial からの変更: 保存つきエンドポイント（`TravelRequestResourceController`・`TravelRequestStore`）、
  共通処理の `TravelWorkflow` への切り出し、`ReviewDecision` の外出し、OpenAPI（`wire/WireSchemas`）、通知（`ApprovalRequestNotifier`）。
  `.sou` と `EnglishWire` は変更していない。
- 実行記録: `reports/curl-stateless.md`（souther-trial の curl-log と同じ 20 ケース。違いは InvalidInput のキー順だけ）、`reports/curl-stored.md`
