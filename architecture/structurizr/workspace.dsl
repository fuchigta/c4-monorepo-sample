/*
 * 出張申請システムの C4 モデル（Structurizr DSL 版）。
 * 同じモデルを LikeC4 でも書いている（../likec4/）。要素の識別子は両方で揃えている。
 *
 * - url は絶対 URL しか受け付けない（相対パスはパースエラー）。リポジトリ内のファイルは ${REPO_URL} からの
 *   URL で書き、tool/ の検証がこの接頭辞をローカルのファイルに読み替えて実在を確かめる。
 * - 要素の url は 1 本だけなので、2 本目以降（ADR・コード）は properties に置く。
 * - ADR（docs/adr）と wiki（docs/wiki）は !adrs / !docs でワークスペースに取り込む。
 */
workspace "出張申請システム" "C4 モノレポ構成サンプル（Structurizr DSL 版）" {

    !identifiers hierarchical

    // GitHub などに置いたときのリポジトリの URL に差し替える。tool/ のリンク検査はこの接頭辞をローカルパスに読み替える。
    !const REPO_URL "https://git.example.com/c4-monorepo-sample/blob/main"

    !adrs ../../docs/adr
    !docs ../../docs/wiki

    model {
        applicant = person "申請者" "出張を申請する社員（一般職・部長・役員のどれでもよい）。" {
            url "${REPO_URL}/docs/wiki/business-rules.md"
        }
        approver = person "上長（承認者）" "承認ルートに応じて申請を審査する部長・役員。" {
            url "${REPO_URL}/docs/wiki/business-rules.md"
        }

        travel = softwareSystem "出張申請システム" "出張の申請・承認ワークフロー。規則は Souther モデルが持つ。" {
            url "${REPO_URL}/docs/wiki/index.md"
            properties {
                "adr" "${REPO_URL}/docs/adr/0002-collect-everything-in-monorepo.md"
            }

            web = container "Web フロントエンド" "申請の作成・一覧・承認の画面。API の型は OpenAPI から生成する。" "React + TypeScript (Vite SPA)" "Browser" {
                url "${REPO_URL}/docs/wiki/screen-spec.md"
                properties {
                    "code" "${REPO_URL}/apps/web/src/App.tsx"
                    "adr" "${REPO_URL}/docs/adr/0003-react-typescript-spa-frontend.md"
                }
            }
            api = container "API" "申請の提出・審査と保存。コアドメインは Souther、境界で英語ワイヤに変換する。" "Spring Boot 4 + Souther 0.5" {
                url "${REPO_URL}/docs/wiki/api-spec.md"
                properties {
                    "code" "${REPO_URL}/apps/api/src/main/souther/travel.sou"
                    "openapi" "${REPO_URL}/apps/api/openapi.json"
                    "adr" "${REPO_URL}/docs/adr/0001-use-souther-for-core-domain.md"
                }
            }
            notifier = container "通知サービス" "承認依頼を承認ルートに応じた承認者へ通知する。" "Go (net/http)" {
                url "${REPO_URL}/docs/wiki/notification-spec.md"
                properties {
                    "code" "${REPO_URL}/services/notifier/main.go"
                    "adr" "${REPO_URL}/docs/adr/0004-notify-approvers-best-effort.md"
                }
            }
            db = container "データベース" "提出後の申請（提出済み・承認済み・却下済み）を保存する。サンプル実装はメモリ上で代用。" "PostgreSQL" "Database" {
                url "${REPO_URL}/docs/wiki/api-spec.md"
            }
        }

        applicant -> travel.web "申請を作成し、状況を確認する" "HTTPS"
        approver -> travel.web "申請を承認・却下する" "HTTPS"
        travel.web -> travel.api "申請の作成・一覧・審査" "JSON/HTTPS (OpenAPI)"
        travel.api -> travel.db "申請を読み書きする" "JDBC"
        travel.api -> travel.notifier "承認依頼を送る（best-effort）" "JSON/HTTP"
        travel.notifier -> approver "承認依頼を通知する" "メール/チャット（サンプルではログ）"

        production = deploymentEnvironment "本番" {
            device = deploymentNode "利用者の端末" "" "PC / スマートフォン" {
                browser = deploymentNode "ブラウザ" "" "Chrome / Edge / Safari" {
                    webInstance = containerInstance travel.web
                }
            }
            cloudflare = deploymentNode "Cloudflare" "" "CDN" {
                url "${REPO_URL}/docs/wiki/deployment.md"
                pages = deploymentNode "Cloudflare Pages" "" "静的ホスティング" {
                    assets = infrastructureNode "SPA の静的アセット" "apps/web/dist を配信する。" "Cloudflare Pages"
                }
            }
            oci = deploymentNode "Oracle Cloud Infrastructure" "" "ap-tokyo-1" {
                url "${REPO_URL}/infra/oci/main.tf"
                vcn = deploymentNode "VCN" "10.0.0.0/16。443 のみ公開、SSH は管理用 CIDR のみ。" "OCI VCN" {
                    url "${REPO_URL}/infra/oci/modules/network/main.tf"
                    properties {
                        "tofu.module" "infra/oci/modules/network"
                    }
                    securityList = infrastructureNode "セキュリティリスト" "ingress: 443（全体）、22（admin_cidr）" "OCI Security List" {
                        url "${REPO_URL}/infra/oci/modules/network/main.tf"
                    }
                    subnet = deploymentNode "パブリックサブネット" "" "10.0.1.0/24" {
                        vm = deploymentNode "VM" "api・notifier・PostgreSQL が同居する 1 台。" "VM.Standard.A1.Flex / Oracle Linux 9" {
                            url "${REPO_URL}/infra/oci/modules/compute/main.tf"
                            properties {
                                "tofu.module" "infra/oci/modules/compute"
                            }
                            jvm = deploymentNode "JVM" "" "Temurin 25" {
                                apiInstance = containerInstance travel.api
                            }
                            notifierInstance = containerInstance travel.notifier
                            postgres = deploymentNode "PostgreSQL サーバ" "" "PostgreSQL" {
                                dbInstance = containerInstance travel.db
                            }
                        }
                    }
                }
            }

            // hierarchical identifiers なので、デプロイメント要素はフルパスで指す
            production.cloudflare.pages.assets -> production.device.browser.webInstance "SPA を配信する" "HTTPS"
            production.oci.vcn.securityList -> production.oci.vcn.subnet.vm.jvm.apiInstance "443 を通す" "HTTPS"
        }
    }

    views {
        systemContext travel "SystemContext" "出張申請システムと利用者" {
            include *
            autolayout lr
        }

        container travel "Containers" "出張申請システムのコンテナ" {
            include *
            autolayout lr
        }

        deployment travel production "Deployment" "本番配置（Cloudflare Pages + OCI VM 1 台）" {
            include *
            autolayout lr
        }

        dynamic travel "SubmitAndNotify" "申請の提出から承認依頼の通知まで" {
            applicant -> travel.web "申請を入力して提出する"
            travel.web -> travel.api "POST /travel-requests"
            travel.api -> travel.db "提出済みとして保存する"
            travel.api -> travel.notifier "POST /approval-requests"
            travel.notifier -> approver "承認依頼を通知する"
            autolayout lr
        }

        styles {
            element "Person" {
                shape person
                background #08427b
                color #ffffff
            }
            element "Software System" {
                background #1168bd
                color #ffffff
            }
            element "Container" {
                background #438dd5
                color #ffffff
            }
            element "Browser" {
                shape WebBrowser
            }
            element "Database" {
                shape cylinder
            }
            element "Infrastructure Node" {
                background #ffffff
                color #000000
            }
        }
    }
}
