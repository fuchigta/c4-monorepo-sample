#!/usr/bin/env bash
# 起動中のアプリ（既定 http://localhost:18080）に代表ケースを投げ、Markdown の実行記録を標準出力に書く。
set -euo pipefail
BASE="${BASE:-http://localhost:18080}"

draft() { # $1 = estimatedCost, $2 = 追加フィールド（任意）
  printf '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":%s%s}' "$1" "${2:-}"
}
# 理由（justification）は役員承認のルートが運ぶ。route はどちらのケースもオブジェクト: 部長承認なら
# {"type":"ManagerApproval"}、役員承認なら {"type":"ExecutiveApproval","justification":"…"}（2026-12-10）。
submitted() { # $1 = route（JSON の値そのまま）, $2 = applicant, $3 = estimatedCost, $4 = 追加フィールド（任意）
  printf '{"applicant":"%s","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":%s%s,"submittedAt":"2027-01-05T09:00:00","route":%s}' "$2" "$3" "${4:-}" "$1"
}
MANAGER='{"type":"ManagerApproval"}'
EXECUTIVE='{"type":"ExecutiveApproval","justification":"役員同席が必要"}'

call() { # $1 = 見出し, $2 = path, $3 = body
  echo "### $1"
  echo
  echo '```console'
  echo "\$ curl -sS -X POST $BASE$2 -H 'Content-Type: application/json' -d '$3'"
  curl -sS --noproxy '*' -X POST "$BASE$2" -H 'Content-Type: application/json' -d "$3" -w '\nHTTP %{http_code}\n'
  echo '```'
  echo
}

echo "# curl の実行記録"
echo
echo "対象: \`java -jar target/souther-trial-0.1.0-SNAPSHOT.jar --server.port=18080\`（$(date -Iseconds) に取得）"
echo
echo "## POST /travel-requests/submit"
echo
call "正常系: 5万円は部長承認で提出される" /travel-requests/submit "$(draft 50000)"
call "境界: ちょうど 100,000 円は部長承認" /travel-requests/submit "$(draft 100000)"
call "境界: 100,001 円で理由なしは理由の記載を求められる（ケースとして返る）" /travel-requests/submit "$(draft 100001)"
call "境界: 100,001 円で理由ありは役員承認に回る" /travel-requests/submit "$(draft 100001 ',"justification":"役員同席が必要"')"
call "不正入力: 負の金額" /travel-requests/submit "$(draft -1)"
call "不正入力: 期間の逆転と空白の行き先（エラーは全部まとめて返る）" /travel-requests/submit '{"applicant":"e-001","destination":"  ","purpose":"顧客訪問","period":{"startsOn":"2027-01-13","endsOn":"2027-01-12"},"estimatedCost":50000}'
call "不正入力: 金額が文字列" /travel-requests/submit "$(draft '"5万"')"

echo "## POST /travel-requests/review"
echo
call "承認系: 部長が部長承認の申請を承認" /travel-requests/review "{\"request\":$(submitted "$MANAGER" e-001 50000),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"m-001\"}}"
call "却下系: 部長が却下（例外ではなく Rejected ケース）" /travel-requests/review "{\"request\":$(submitted "$MANAGER" e-001 50000),\"decision\":{\"type\":\"Reject\",\"reviewer\":\"m-001\",\"comment\":\"オンラインで足りる\"}}"
call "権限なし: 役員承認の申請を部長が承認しようとする" /travel-requests/review "{\"request\":$(submitted "$EXECUTIVE" e-001 100001),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"m-001\"}}"
call "権限なし: 申請者本人が審査する" /travel-requests/review "{\"request\":$(submitted "$MANAGER" m-001 50000),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"m-001\"}}"
call "台帳にいない審査者" /travel-requests/review "{\"request\":$(submitted "$MANAGER" e-001 50000),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"z-999\"}}"
call "不正入力: decision の type が未知" /travel-requests/review "{\"request\":$(submitted "$MANAGER" e-001 50000),\"decision\":{\"type\":\"Escalate\",\"reviewer\":\"m-001\"}}"

echo "## 境界変換の確認（英語ワイヤ ⇔ 日本語モデル）"
echo
echo "変換は EnglishWire（src/main/java/trial/app/EnglishWire.java）に集約。列挙値を変換するのは grade と type（route のケース名を含む）の値の位置だけ。"
echo
call "自由文は変換しない: 行き先・目的・理由に列挙値やキー名と同じ文字列を入れても化けない" /travel-requests/submit '{"applicant":"e-001","destination":"部長承認","purpose":"Approve","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"justification":"ManagerApproval"}'
call "自由文は変換しない: 却下コメントに列挙値（日本語・英語）を入れても化けない" /travel-requests/review "{\"request\":$(submitted "$MANAGER" e-001 50000),\"decision\":{\"type\":\"Reject\",\"reviewer\":\"m-001\",\"comment\":\"却下 Reject 役員承認\"}}"
call "日本語のキーは英語ワイヤでは未知の名前（必須欠落になる）" /travel-requests/submit '{"申請者":"e-001","行き先":"大阪","目的":"顧客訪問","出張期間":{"出発日":"2027-01-12","帰着日":"2027-01-13"},"予定費用":50000}'
call "日本語の列挙値は英語ワイヤでは未知の値（not_allowed になる）" /travel-requests/review "{\"request\":$(submitted '{"type":"部長承認"}' e-001 50000),\"decision\":{\"type\":\"承認\",\"reviewer\":\"m-001\"}}"
call "役員承認のルートに理由がない（旧形式: route が文字列で justification が外）は受け付けない" /travel-requests/review "{\"request\":$(submitted '"ExecutiveApproval"' e-001 100001 ',"justification":"役員同席が必要"'),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"x-001\"}}"
call "役員承認の申請を役員が承認すると、承認済みにも理由が残る" /travel-requests/review "{\"request\":$(submitted "$EXECUTIVE" e-001 100001),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"x-001\"}}"
call "部長承認のルートを文字列（旧形式: \"ManagerApproval\"）で送っても受け付けない" /travel-requests/review "{\"request\":$(submitted '"ManagerApproval"' e-001 50000),\"decision\":{\"type\":\"Approve\",\"reviewer\":\"m-001\"}}"
