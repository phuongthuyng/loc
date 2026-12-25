import { useRouter } from "expo-router";
import { Button } from "@/components/button";
import { Landmark } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Total } from "@/components/total";
import { Card, Empty, Facts, Loading, Pending, Row, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { date } from "@/lib/format";
import { percent, toNumber, vnd } from "@/lib/money";
import type { Deposit, Rate } from "@/lib/types";

const CLOSED: Record<Exclude<Deposit["status"], "OPEN">, string> = { PAID_OUT: "Đã trả về tài khoản", RENEWED: "Đã gửi tiếp", CLOSED_EARLY: "Tất toán trước hạn" };

export default function Savings() {
  const router = useRouter();
  const { data: deposits, error, mutate } = useBank<Deposit[]>("/savings");
  const { data: rates } = useBank<Rate[]>("/savings/rates");
  const open = deposits?.filter((d) => d.status === "OPEN") ?? [];
  const closed = deposits?.filter((d) => d.status !== "OPEN") ?? [];
  const sum = (pick: (d: Deposit) => number) => open.reduce((total, d) => total + pick(d), 0);
  return (
    <Screen title="Tiết kiệm" refreshable footer={<Button onPress={() => router.push("/savings/open")}>Mở sổ mới</Button>}>
      {open.length > 0 && (
        <Total label="Đang gửi" value={vnd(sum((d) => toNumber(d.principal)))}><T color="surface">Lãi khi đến hạn {vnd(sum((d) => toNumber(d.interestAtMaturity)))}</T></Total>
      )}
      <Card title="Sổ của tôi">
        {!deposits ? <Pending error={error} retry={() => mutate()} /> : !open.length
          ? <Empty Icon={Landmark} title="Chưa có sổ nào">Gửi từ 100.000đ, lãi được giữ nguyên tới ngày đến hạn.</Empty>
          : open.map((d) => <Row key={d.id} left={<Tile Icon={Landmark} tone="brand" />} title={`Sổ ${d.termMonths} tháng`} text={`${percent(Number(d.rate))}/năm · đến hạn ${date(d.maturesOn)}`} right={vnd(toNumber(d.principal))} onPress={() => router.push(`/savings/${d.id}`)} />)}
      </Card>
      <Card title="Lãi suất hôm nay">{rates ? <Facts items={rates.map((r) => [`${r.termMonths} tháng`, `${percent(Number(r.rate))}/năm`])} /> : <Loading />}</Card>
      {closed.length > 0 && <Card title="Sổ đã đóng">{closed.map((d) => <Row key={d.id} title={`${d.termMonths} tháng, ${vnd(toNumber(d.principal))}`} text={`${CLOSED[d.status as keyof typeof CLOSED]}, lãi ${vnd(toNumber(d.interest))}`} />)}</Card>}
    </Screen>
  );
}
