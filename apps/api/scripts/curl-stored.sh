#!/usr/bin/env bash
# 保存つきエンドポイント（Web フロントエンド用）の代表ケース。起動中の api（既定 http://localhost:18080）に投げる。
# 申請の作成 → 一覧 → 承認、役員承認ルートの権限なし → 却下、二重審査の 409 を順に確かめる。
set -euo pipefail
BASE="${BASE:-http://localhost:18080}"
c() { # $1 = method, $2 = path, $3 = body（任意）
  echo "\$ curl -X $1 $2 ${3:+-d '$3'}" >&2
  if [ -n "${3:-}" ]; then
    curl -sS --noproxy '*' -X "$1" "$BASE$2" -H 'Content-Type: application/json' -d "$3" -w '\nHTTP %{http_code}\n'
  else
    curl -sS --noproxy '*' -X "$1" "$BASE$2" -w '\nHTTP %{http_code}\n'
  fi
}
draft() { printf '{"applicant":"e-001","destination":"%s","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":%s%s}' "$1" "$2" "${3:-}"; }

echo "## 部長承認: 作成 → 承認 → 二重審査は 409"
r=$(c POST /travel-requests "$(draft 大阪 50000)"); echo "$r"
id=$(echo "$r" | head -1 | python3 -c 'import json,sys;print(json.load(sys.stdin)["id"])')
c POST "/travel-requests/$id/review" '{"type":"Approve","reviewer":"m-001"}'
c POST "/travel-requests/$id/review" '{"type":"Approve","reviewer":"m-001"}'

echo "## 役員承認: 理由なしは 422 → 理由ありで作成 → 部長は 403 → 役員が却下"
c POST /travel-requests "$(draft 福岡 150000)"
r=$(c POST /travel-requests "$(draft 福岡 150000 ',"justification":"役員同席が必要"')"); echo "$r"
id=$(echo "$r" | head -1 | python3 -c 'import json,sys;print(json.load(sys.stdin)["id"])')
c POST "/travel-requests/$id/review" '{"type":"Approve","reviewer":"m-001"}'
c POST "/travel-requests/$id/review" '{"type":"Reject","reviewer":"x-001","comment":"今期は見送り"}'

echo "## 一覧と 404"
c GET /travel-requests
c POST /travel-requests/TR-9999/review '{"type":"Approve","reviewer":"m-001"}'
