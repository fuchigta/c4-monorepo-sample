# curl の実行記録

対象: `java -jar target/souther-trial-0.1.0-SNAPSHOT.jar --server.port=18080`（2026-12-11T23:22:56+09:00 に取得）

## POST /travel-requests/submit

### 正常系: 5万円は部長承認で提出される

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2026-12-11T23:22:57","route":{"type":"ManagerApproval"},"type":"Submitted"}
HTTP 200
```

### 境界: ちょうど 100,000 円は部長承認

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100000}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100000,"submittedAt":"2026-12-11T23:22:57","route":{"type":"ManagerApproval"},"type":"Submitted"}
HTTP 200
```

### 境界: 100,001 円で理由なしは理由の記載を求められる（ケースとして返る）

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001}'
{"limit":100000,"estimatedCost":100001,"type":"JustificationRequired"}
HTTP 422
```

### 境界: 100,001 円で理由ありは役員承認に回る

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"justification":"役員同席が必要"}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"submittedAt":"2026-12-11T23:22:57","route":{"justification":"役員同席が必要","type":"ExecutiveApproval"},"type":"Submitted"}
HTTP 200
```

### 不正入力: 負の金額

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":-1}'
{"type":"InvalidInput","issues":[{"path":"/estimatedCost","code":"out_of_range","message":"must be non-negative","meta":{"actual":-1,"min":0}}]}
HTTP 400
```

### 不正入力: 期間の逆転と空白の行き先（エラーは全部まとめて返る）

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"  ","purpose":"顧客訪問","period":{"startsOn":"2027-01-13","endsOn":"2027-01-12"},"estimatedCost":50000}'
{"type":"InvalidInput","issues":[{"path":"/destination","code":"invariant_violation","message":"invariant violated on trial.出張.行き先: 空でない","meta":{"clause":"空でない","module":"trial.出張","type":"行き先"}},{"path":"/period","code":"invariant_violation","message":"invariant violated on trial.出張.出張期間: 逆転しない","meta":{"clause":"逆転しない","module":"trial.出張","type":"出張期間"}}]}
HTTP 400
```

### 不正入力: 金額が文字列

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":"5万"}'
{"type":"InvalidInput","issues":[{"path":"/estimatedCost","code":"type_mismatch","message":"expected long","meta":{"actual":"string","expected":"long"}}]}
HTTP 400
```

## POST /travel-requests/review

### 承認系: 部長が部長承認の申請を承認

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Approve","reviewer":"m-001"}}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00","route":{"type":"ManagerApproval"},"approvedAt":"2026-12-11T23:22:57","approvedBy":"m-001","type":"Approved"}
HTTP 200
```

### 却下系: 部長が却下（例外ではなく Rejected ケース）

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Reject","reviewer":"m-001","comment":"オンラインで足りる"}}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00","route":{"type":"ManagerApproval"},"rejectedAt":"2026-12-11T23:22:57","rejectedBy":"m-001","comment":"オンラインで足りる","type":"Rejected"}
HTTP 200
```

### 権限なし: 役員承認の申請を部長が承認しようとする

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ExecutiveApproval","justification":"役員同席が必要"}},"decision":{"type":"Approve","reviewer":"m-001"}}'
{"type":"NotAuthorized"}
HTTP 403
```

### 権限なし: 申請者本人が審査する

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"m-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Approve","reviewer":"m-001"}}'
{"type":"NotAuthorized"}
HTTP 403
```

### 台帳にいない審査者

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Approve","reviewer":"z-999"}}'
{"type":"UnknownEmployee"}
HTTP 422
```

### 不正入力: decision の type が未知

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Escalate","reviewer":"m-001"}}'
{"type":"InvalidInput","issues":[{"path":"/decision/type","code":"not_allowed","message":"must be one of [Approve, Reject]","meta":{"allowed":["Approve","Reject"]}}]}
HTTP 400
```

## 境界変換の確認（英語ワイヤ ⇔ 日本語モデル）

変換は EnglishWire（src/main/java/trial/app/EnglishWire.java）に集約。列挙値を変換するのは grade と type（route のケース名を含む）の値の位置だけ。

### 自由文は変換しない: 行き先・目的・理由に列挙値やキー名と同じ文字列を入れても化けない

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"applicant":"e-001","destination":"部長承認","purpose":"Approve","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"justification":"ManagerApproval"}'
{"applicant":"e-001","destination":"部長承認","purpose":"Approve","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"submittedAt":"2026-12-11T23:22:57","route":{"justification":"ManagerApproval","type":"ExecutiveApproval"},"type":"Submitted"}
HTTP 200
```

### 自由文は変換しない: 却下コメントに列挙値（日本語・英語）を入れても化けない

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ManagerApproval"}},"decision":{"type":"Reject","reviewer":"m-001","comment":"却下 Reject 役員承認"}}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00","route":{"type":"ManagerApproval"},"rejectedAt":"2026-12-11T23:22:57","rejectedBy":"m-001","comment":"却下 Reject 役員承認","type":"Rejected"}
HTTP 200
```

### 日本語のキーは英語ワイヤでは未知の名前（必須欠落になる）

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/submit -H 'Content-Type: application/json' -d '{"申請者":"e-001","行き先":"大阪","目的":"顧客訪問","出張期間":{"出発日":"2027-01-12","帰着日":"2027-01-13"},"予定費用":50000}'
{"type":"InvalidInput","issues":[{"path":"/applicant","code":"required","message":"is required","meta":{}},{"path":"/destination","code":"required","message":"is required","meta":{}},{"path":"/purpose","code":"required","message":"is required","meta":{}},{"path":"/period","code":"required","message":"is required","meta":{}},{"path":"/estimatedCost","code":"required","message":"is required","meta":{}}]}
HTTP 400
```

### 日本語の列挙値は英語ワイヤでは未知の値（not_allowed になる）

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":{"type":"部長承認"}},"decision":{"type":"承認","reviewer":"m-001"}}'
{"type":"InvalidInput","issues":[{"path":"/request/route/type","code":"not_allowed","message":"must be one of [ExecutiveApproval, ManagerApproval]","meta":{"allowed":["ExecutiveApproval","ManagerApproval"]}},{"path":"/decision/type","code":"not_allowed","message":"must be one of [Approve, Reject]","meta":{"allowed":["Approve","Reject"]}}]}
HTTP 400
```

### 役員承認のルートに理由がない（旧形式: route が文字列で justification が外）は受け付けない

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"justification":"役員同席が必要","submittedAt":"2027-01-05T09:00:00","route":"ExecutiveApproval"},"decision":{"type":"Approve","reviewer":"x-001"}}'
{"type":"InvalidInput","issues":[{"path":"/request/route","code":"type_mismatch","message":"expected object","meta":{"actual":"string","expected":"object"}}]}
HTTP 400
```

### 役員承認の申請を役員が承認すると、承認済みにも理由が残る

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"submittedAt":"2027-01-05T09:00:00","route":{"type":"ExecutiveApproval","justification":"役員同席が必要"}},"decision":{"type":"Approve","reviewer":"x-001"}}'
{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":100001,"submittedAt":"2027-01-05T09:00","route":{"justification":"役員同席が必要","type":"ExecutiveApproval"},"approvedAt":"2026-12-11T23:22:57","approvedBy":"x-001","type":"Approved"}
HTTP 200
```

### 部長承認のルートを文字列（旧形式: "ManagerApproval"）で送っても受け付けない

```console
$ curl -sS -X POST http://localhost:18080/travel-requests/review -H 'Content-Type: application/json' -d '{"request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2027-01-05T09:00:00","route":"ManagerApproval"},"decision":{"type":"Approve","reviewer":"m-001"}}'
{"type":"InvalidInput","issues":[{"path":"/request/route","code":"type_mismatch","message":"expected object","meta":{"actual":"string","expected":"object"}}]}
HTTP 400
```

