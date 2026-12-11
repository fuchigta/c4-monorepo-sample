import { useCallback, useEffect, useId, useState, type FormEvent } from "react";
import {
  api,
  describeRefusal,
  yen,
  type Decision,
  type Draft,
  type StoredTravelRequest,
  type TravelRequest,
} from "./api/client";

// 認証はサンプルの範囲外（docs/wiki/screen-spec.md）。api の社員台帳と同じ固定ユーザーを切り替えて操作する。
const USERS = [
  { id: "e-001", label: "田中 申請者（一般職）" },
  { id: "m-001", label: "山田 部長（部長）" },
  { id: "x-001", label: "佐藤 役員（役員）" },
] as const;
type UserId = (typeof USERS)[number]["id"];

export function App() {
  const [user, setUser] = useState<UserId>("e-001");
  const [items, setItems] = useState<StoredTravelRequest[]>([]);
  const [loadError, setLoadError] = useState<string | null>(null);

  const reload = useCallback(async () => {
    const { data, error } = await api.GET("/travel-requests");
    if (error !== undefined || data === undefined) {
      setLoadError("一覧を取得できませんでした。api が起動しているか確認してください。");
      return;
    }
    setLoadError(null);
    setItems(data);
  }, []);

  useEffect(() => {
    void reload();
  }, [reload]);

  return (
    <main>
      <header>
        <h1>出張申請</h1>
        <label>
          操作するユーザー{" "}
          <select value={user} onChange={(e) => setUser(e.target.value as UserId)}>
            {USERS.map((u) => (
              <option key={u.id} value={u.id}>
                {u.label}
              </option>
            ))}
          </select>
        </label>
      </header>
      <DraftForm applicant={user} onSubmitted={reload} />
      <section aria-labelledby="list-heading">
        <h2 id="list-heading">申請一覧</h2>
        {loadError && <p role="alert" className="error">エラー: {loadError}</p>}
        <RequestTable items={items} reviewer={user} onReviewed={reload} />
      </section>
    </main>
  );
}

function DraftForm({ applicant, onSubmitted }: { applicant: UserId; onSubmitted: () => void }) {
  const id = useId();
  const [messages, setMessages] = useState<string[]>([]);
  const [done, setDone] = useState<string | null>(null);

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    const justification = String(form.get("justification") ?? "").trim();
    const draft: Draft = {
      applicant,
      destination: String(form.get("destination")),
      purpose: String(form.get("purpose")),
      period: { startsOn: String(form.get("startsOn")), endsOn: String(form.get("endsOn")) },
      estimatedCost: Number(form.get("estimatedCost")),
      ...(justification ? { justification } : {}),
    };
    const { data, error } = await api.POST("/travel-requests", { body: draft });
    if (data) {
      setMessages([]);
      setDone(`${data.id} を提出しました（${routeLabel(data.request)}）。`);
      onSubmitted();
    } else if (error) {
      setDone(null);
      setMessages(describeRefusal(error));
    }
  }

  return (
    <section aria-labelledby={`${id}-heading`}>
      <h2 id={`${id}-heading`}>新しい申請（申請者: {applicant}）</h2>
      <form onSubmit={submit} className="draft">
        <label>
          行き先
          <input name="destination" required />
        </label>
        <label>
          目的
          <input name="purpose" required />
        </label>
        <label>
          出発日
          <input name="startsOn" type="date" required />
        </label>
        <label>
          帰着日
          <input name="endsOn" type="date" required />
        </label>
        <label>
          予定費用（円）
          <span className="hint" id={`${id}-cost-hint`}>100,000 円を超えると役員承認になり、理由が必要です。</span>
          <input name="estimatedCost" type="number" min={0} step={1} required aria-describedby={`${id}-cost-hint`} />
        </label>
        <label>
          理由（上限超えのときだけ）
          <textarea name="justification" rows={2} />
        </label>
        <button type="submit">提出する</button>
      </form>
      {done && <p role="status">{done}</p>}
      {messages.length > 0 && (
        <div role="alert" className="error">
          <p>エラー: 提出できませんでした。</p>
          <ul>
            {messages.map((m) => (
              <li key={m}>{m}</li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}

function RequestTable({
  items,
  reviewer,
  onReviewed,
}: {
  items: StoredTravelRequest[];
  reviewer: UserId;
  onReviewed: () => void;
}) {
  const [messages, setMessages] = useState<string[]>([]);

  async function review(id: string, decision: Decision) {
    const { data, error } = await api.POST("/travel-requests/{id}/review", {
      params: { path: { id } },
      body: decision,
    });
    setMessages(data ? [] : error ? describeRefusal(error) : []);
    onReviewed();
  }

  if (items.length === 0) return <p>まだ申請はありません。</p>;
  return (
    <>
      {messages.length > 0 && (
        <div role="alert" className="error">
          エラー: {messages.join(" ")}
        </div>
      )}
      <table>
        <thead>
          <tr>
            <th scope="col">ID</th>
            <th scope="col">申請者</th>
            <th scope="col">行き先 / 目的</th>
            <th scope="col">期間</th>
            <th scope="col">予定費用</th>
            <th scope="col">承認ルート</th>
            <th scope="col">状態</th>
            <th scope="col">操作（審査者: {reviewer}）</th>
          </tr>
        </thead>
        <tbody>
          {items.map(({ id, request }) => (
            <tr key={id}>
              <th scope="row">{id}</th>
              <td>{request.applicant}</td>
              <td>
                {request.destination} / {request.purpose}
              </td>
              <td>
                {request.period.startsOn} 〜 {request.period.endsOn}
              </td>
              <td className="num">{yen(request.estimatedCost)}</td>
              <td>{routeLabel(request)}</td>
              <td>{statusLabel(request)}</td>
              <td>
                {request.type === "Submitted" ? (
                  <ReviewActions onDecide={(d) => review(id, d)} reviewer={reviewer} />
                ) : (
                  "—"
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

function ReviewActions({ reviewer, onDecide }: { reviewer: UserId; onDecide: (d: Decision) => void }) {
  const [comment, setComment] = useState("");
  const commentId = useId();
  return (
    <div className="actions">
      <button type="button" onClick={() => onDecide({ type: "Approve", reviewer })}>
        承認
      </button>
      <label htmlFor={commentId} className="visually-hidden">
        却下コメント
      </label>
      <input
        id={commentId}
        placeholder="却下コメント"
        value={comment}
        onChange={(e) => setComment(e.target.value)}
      />
      <button
        type="button"
        disabled={comment.trim() === ""}
        onClick={() => onDecide({ type: "Reject", reviewer, comment })}
      >
        却下
      </button>
    </div>
  );
}

function routeLabel(r: TravelRequest): string {
  switch (r.route.type) {
    case "ManagerApproval":
      return "部長承認";
    case "ExecutiveApproval":
      return `役員承認（理由: ${r.route.justification}）`;
  }
}

function statusLabel(r: TravelRequest): string {
  switch (r.type) {
    case "Submitted":
      return "審査待ち";
    case "Approved":
      return `承認済み（${r.approvedBy}、${r.approvedAt}）`;
    case "Rejected":
      return `却下済み（${r.rejectedBy}: ${r.comment}）`;
  }
}
