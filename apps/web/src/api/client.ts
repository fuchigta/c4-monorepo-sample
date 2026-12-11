// API クライアント。型は apps/api/openapi.json から生成した schema.d.ts（pnpm gen:api）だけを使い、手書きしない。
import createClient from "openapi-fetch";
import type { components, paths } from "./schema";

export type Schemas = components["schemas"];
export type Draft = Schemas["Draft"];
export type StoredTravelRequest = Schemas["StoredTravelRequest"];
export type TravelRequest = Schemas["TravelRequest"];
export type Decision = Schemas["Decision"];

export const api = createClient<paths>({
  baseUrl: import.meta.env.VITE_API_BASE_URL ?? "",
});

/** 提出・審査が成立しなかったときの応答（業務上の「だめ」と入力エラー）。 */
export type Refusal =
  | Schemas["InvalidInput"]
  | Schemas["JustificationRequired"]
  | Schemas["NotAuthorized"]
  | Schemas["UnknownEmployee"]
  | Schemas["NotFound"]
  | Schemas["AlreadyReviewed"];

/** 応答のケースを利用者向けの文に直す。type で網羅的に分岐する（ケースが増えると型エラーになる）。 */
export function describeRefusal(r: Refusal): string[] {
  switch (r.type) {
    case "InvalidInput":
      return r.issues.map((i) => `${i.path}: ${i.message}`);
    case "JustificationRequired":
      return [`予定費用 ${yen(r.estimatedCost)} は上限 ${yen(r.limit)} を超えています。役員承認に回すための理由を書いてください。`];
    case "NotAuthorized":
      return ["この申請を審査する権限がありません（本人の申請、または職位が承認ルートに足りません）。"];
    case "UnknownEmployee":
      return ["審査者が社員台帳にいません。"];
    case "NotFound":
      return [`申請 ${r.id} が見つかりません。`];
    case "AlreadyReviewed":
      return [`申請 ${r.current.id} はすでに審査済みです。`];
  }
}

export const yen = (n: number) => `${n.toLocaleString("ja-JP")} 円`;
