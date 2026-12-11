## 部長承認: 作成 → 承認 → 二重審査は 409
$ curl -X POST /travel-requests -d '{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000}'
{"id":"TR-0001","request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2026-12-11T23:24:08","route":{"type":"ManagerApproval"},"type":"Submitted"}}
HTTP 201
$ curl -X POST /travel-requests/TR-0001/review -d '{"type":"Approve","reviewer":"m-001"}'
{"id":"TR-0001","request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2026-12-11T23:24:08","route":{"type":"ManagerApproval"},"approvedAt":"2026-12-11T23:24:08","approvedBy":"m-001","type":"Approved"}}
HTTP 200
$ curl -X POST /travel-requests/TR-0001/review -d '{"type":"Approve","reviewer":"m-001"}'
{"current":{"id":"TR-0001","request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2026-12-11T23:24:08","route":{"type":"ManagerApproval"},"approvedAt":"2026-12-11T23:24:08","approvedBy":"m-001","type":"Approved"}},"type":"AlreadyReviewed"}
HTTP 409
## 役員承認: 理由なしは 422 → 理由ありで作成 → 部長は 403 → 役員が却下
$ curl -X POST /travel-requests -d '{"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":150000}'
{"limit":100000,"estimatedCost":150000,"type":"JustificationRequired"}
HTTP 422
$ curl -X POST /travel-requests -d '{"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":150000,"justification":"役員同席が必要"}'
{"id":"TR-0002","request":{"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":150000,"submittedAt":"2026-12-11T23:24:08","route":{"justification":"役員同席が必要","type":"ExecutiveApproval"},"type":"Submitted"}}
HTTP 201
$ curl -X POST /travel-requests/TR-0002/review -d '{"type":"Approve","reviewer":"m-001"}'
{"type":"NotAuthorized"}
HTTP 403
$ curl -X POST /travel-requests/TR-0002/review -d '{"type":"Reject","reviewer":"x-001","comment":"今期は見送り"}'
{"id":"TR-0002","request":{"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":150000,"submittedAt":"2026-12-11T23:24:08","route":{"justification":"役員同席が必要","type":"ExecutiveApproval"},"rejectedAt":"2026-12-11T23:24:08","rejectedBy":"x-001","comment":"今期は見送り","type":"Rejected"}}
HTTP 200
## 一覧と 404
$ curl -X GET /travel-requests 
[{"id":"TR-0001","request":{"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":50000,"submittedAt":"2026-12-11T23:24:08","route":{"type":"ManagerApproval"},"approvedAt":"2026-12-11T23:24:08","approvedBy":"m-001","type":"Approved"}},{"id":"TR-0002","request":{"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":150000,"submittedAt":"2026-12-11T23:24:08","route":{"justification":"役員同席が必要","type":"ExecutiveApproval"},"rejectedAt":"2026-12-11T23:24:08","rejectedBy":"x-001","comment":"今期は見送り","type":"Rejected"}}]
HTTP 200
$ curl -X POST /travel-requests/TR-9999/review -d '{"type":"Approve","reviewer":"m-001"}'
{"type":"NotFound","id":"TR-9999"}
HTTP 404
