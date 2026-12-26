import { Eye, ShieldCheck } from "lucide-react";
import { useState } from "react";
import { LoadFailure } from "@/components/failure";
import { Badge, Button, Dialog, Facts, Loading, Notice, Panel, Problem, ReasonDialog, useAction, useToast } from "@/components/ui";
import { api, post, reloadAll, useApi } from "@/lib/api";
import { date, shortTime } from "@/lib/format";
import { IDENTITY_REASON, IDENTITY_STATUS } from "@/lib/labels";
import type { IdentityCase, IdentityPhoto } from "@/lib/types";

const PHOTOS: Record<IdentityPhoto, string> = { FRONT: "Mặt trước", BACK: "Mặt sau", FACE: "Chân dung" };

const DECISIONS = {
  retake: { title: "Yêu cầu chụp lại", action: "Gửi cho khách", done: "Đã yêu cầu chụp lại", danger: false },
  rejection: { title: "Từ chối hồ sơ", action: "Từ chối", done: "Đã từ chối hồ sơ", danger: true },
};

export function IdentityReview({ id }: { id: string }) {
  const { data, error } = useApi<IdentityCase>(`/identity-checks/${id}`);
  const [decision, setDecision] = useState<keyof typeof DECISIONS>();
  const [photo, setPhoto] = useState<{ kind: IdentityPhoto; content: string }>();
  const action = useAction();
  const toast = useToast();
  if (!data) return <Panel>{error ? <LoadFailure error={error} /> : <Loading />}</Panel>;
  const { check, faceScore } = data;
  const decide = async (path: string, body: object, done: string) => {
    await post(`/identity-checks/${id}/${path}`, body);
    toast(done);
    await reloadAll();
  };
  // Asked for one by one, because every look at a photo is logged.
  const open = (kind: IdentityPhoto) => action.run(async () => setPhoto({ kind, content: (await api<{ content: string }>(`/identity-checks/${id}/photos/${kind}`)).content }));
  return (
    <Panel title={check.fullName} action={<Badge label={IDENTITY_STATUS[check.status] ?? IDENTITY_STATUS.IN_REVIEW!} />}>
      <div className="mb-3 grid grid-cols-3 gap-3">
        {data.photos.map((kind) => (
          <button key={kind} type="button" disabled={action.busy} onClick={() => void open(kind)} className="grid min-h-24 place-content-center justify-items-center gap-2 rounded-md bg-subtle text-sm font-semibold hover:bg-line">
            <Eye size={20} aria-hidden />{PHOTOS[kind]}
          </button>
        ))}
      </div>
      <Facts
        items={[
          ["Số CCCD", check.cardNumber],
          ["Ngày sinh", date(check.birthDate)],
          ["Có giá trị đến", check.cardExpiresOn ? date(check.cardExpiresOn) : "Không thời hạn"],
          ["Lý do cần xem", check.reason ? IDENTITY_REASON[check.reason] : "Hồ sơ mới"],
          ["Danh sách cảnh báo", data.watchlisted ? "Có trùng" : "Không trùng"],
          ["Thiết bị", data.accountsOnDevice ? `${data.accountsOnDevice} hồ sơ trên máy này` : "Không rõ"],
          ["Gửi lúc", shortTime(check.createdAt)],
          ["Mã hồ sơ", check.reference],
        ]}
      />
      <div className="mt-3 space-y-3">
        {faceScore !== null && <Notice tone={faceScore < data.sureFrom ? "warning" : "brand"}>{`Khuôn mặt khớp ${faceScore}%, ngưỡng tự duyệt ${data.sureFrom}%`}</Notice>}
        <Notice icon={<ShieldCheck size={18} aria-hidden />}>Mỗi lần mở ảnh giấy tờ đều được ghi vào nhật ký.</Notice>
        <Problem error={action.error} />
        <Button className="w-full" busy={action.busy} onClick={() => void action.run(() => decide("approval", {}, `Đã duyệt ${check.fullName}`))}>Duyệt hồ sơ</Button>
        <div className="grid grid-cols-2 gap-3">
          <Button variant="outline" onClick={() => setDecision("rejection")}>Từ chối</Button>
          <Button variant="outline" onClick={() => setDecision("retake")}>Yêu cầu chụp lại</Button>
        </div>
      </div>
      {photo && (
        <Dialog title={PHOTOS[photo.kind]} onClose={() => setPhoto(undefined)}>
          <img src={`data:${photo.content.startsWith("iVBOR") ? "image/png" : "image/jpeg"};base64,${photo.content}`} alt={PHOTOS[photo.kind]} className="mb-4 min-h-24 w-full rounded-md bg-subtle object-contain" />
          <Button className="w-full" variant="outline" onClick={() => setPhoto(undefined)}>Đóng</Button>
        </Dialog>
      )}
      {decision && (
        <ReasonDialog
          {...DECISIONS[decision]} text={check.fullName} label="Nói với khách" hint="Khách đọc được nội dung này" onClose={() => setDecision(undefined)}
          onSubmit={(reason) => decide(decision, { reason }, DECISIONS[decision].done)}
        />
      )}
    </Panel>
  );
}
