import { useRouter } from "expo-router";
import { Pressable, View } from "react-native";
import { Button } from "@/components/button";
import { Sprout } from "@/components/icons";
import { Screen } from "@/components/screen";
import { T } from "@/components/text";
import { Total } from "@/components/total";
import { Card, Empty, Pending, Progress, Tile } from "@/components/ui";
import { useBank } from "@/lib/api";
import { toNumber, vnd } from "@/lib/money";
import type { Jar } from "@/lib/types";
import { colors, radius } from "@/theme";

export default function Jars() {
  const router = useRouter();
  const { data, error, mutate } = useBank<Jar[]>("/jars");
  const jars = data?.filter((j) => j.status === "OPEN") ?? [];
  return (
    <Screen title="Hũ Lộc" refreshable footer={<Button onPress={() => router.push("/jars/new")}>Tạo hũ mới</Button>}>
      {!data && <Card><Pending error={error} retry={() => mutate()} /></Card>}
      {data && !jars.length && <Card><Empty Icon={Sprout} tone="accent" title="Chưa có hũ nào">Để dành cho một chuyến đi, một món đồ, hay quỹ dự phòng. Rút lúc nào cũng được.</Empty></Card>}
      {jars.length > 0 && <Total tone="accent" label="Đang để dành" value={vnd(jars.reduce((sum, j) => sum + toNumber(j.balance), 0))} />}
      {jars.map((j) => (
        <Pressable key={j.id} role="button" onPress={() => router.push(`/jars/${j.id}`)} style={({ pressed }) => [{ backgroundColor: colors.surface, borderRadius: radius.lg, padding: 16, gap: 12 }, pressed && { opacity: 0.7 }]}>
          <View style={{ flexDirection: "row", gap: 12, alignItems: "center" }}>
            <Tile Icon={Sprout} tone="accent" />
            <View style={{ flex: 1 }}><T weight="semibold" numberOfLines={1}>{j.name}</T><T size="caption" color="ink3">{j.percent}% của {vnd(toNumber(j.target))}</T></View>
            <T weight="semibold">{vnd(toNumber(j.balance))}</T>
          </View>
          <Progress percent={j.percent} label={j.name} />
        </Pressable>
      ))}
    </Screen>
  );
}
