import { useState } from "react";
import { Button } from "@/components/button";
import { ResultHead } from "@/components/result";
import { Screen, useBack } from "@/components/screen";
import { Card, Pending } from "@/components/ui";
import { bank, reloadAll, useBank } from "@/lib/api";
import type { IdentityCheck, Profile } from "@/lib/types";
import { CardAndFace, Retake } from "@/screens/card-and-face";
import { CheckInReview } from "@/screens/check-in-review";

const TITLE = "Định danh";

export default function Identity() {
  const back = useBack();
  const { data: profile, error, mutate } = useBank<Profile>("/profile");
  const [sent, setSent] = useState<IdentityCheck | null>(null);
  const [again, setAgain] = useState(false);
  if (!profile) return <Screen title={TITLE}><Card><Pending error={error} retry={mutate} /></Card></Screen>;
  const check = again ? null : sent ?? (profile.check?.status === "IN_REVIEW" ? profile.check : null);
  if (check?.status === "IN_REVIEW") {
    return <CheckInReview check={check} onClose={back} onDemo={async () => { await bank("/demo/identity-checks/approval", { method: "POST" }); await reloadAll(); setSent({ ...check, status: "APPROVED" }); }} />;
  }
  if (check?.status === "RETAKE") return <Retake title={TITLE} onBack={back} onAgain={() => setAgain(true)} />;
  if (check) return <Screen tone="surface" title={TITLE} onBack={null} footer={<Button onPress={back}>Xong</Button>}><ResultHead kind="success" title="Đã định danh xong">Bạn dùng được mọi dịch vụ của Lộc.</ResultHead></Screen>;
  return (
    <CardAndFace title={TITLE} name={profile.fullName} onBack={back} onPhotos={async (photos) => {
      setSent(await bank<IdentityCheck>("/profile/identity-checks", { method: "POST", body: photos }));
      setAgain(false);
      await reloadAll();
    }} />
  );
}
