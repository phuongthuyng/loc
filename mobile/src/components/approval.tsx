import type { ReactNode } from "react";
import { View } from "react-native";
import { Button } from "./button";
import { Globe } from "./icons";
import { Screen } from "./screen";
import { T } from "./text";
import { Card, Facts, Notice, Problem, Tile, type Fact } from "./ui";

type Props = {
  title: string; text: string; facts: Fact[]; warning: string; yes: string; no: string; busy: boolean; error: unknown;
  onYes: () => void; onNo: () => void; children?: ReactNode;
};

/** Something that the website asks for and only this phone can allow. */
export const Approval = ({ title, text, facts, warning, yes, no, busy, error, onYes, onNo, children }: Props) => (
  <Screen footer={<><Button disabled={busy} onPress={onYes}>{yes}</Button><Button variant="outline" disabled={busy} onPress={onNo}>{no}</Button></>}>
    <View style={{ alignItems: "center", gap: 8, paddingVertical: 12 }}>
      <Tile Icon={Globe} tone="brand" size={72} round />
      <T size="h2" weight="semibold" role="heading" center style={{ marginTop: 8 }}>{title}</T>
      <T color="ink2" center>{text}</T>
    </View>
    <Card><Facts items={facts} /></Card>
    <Notice tone="warning">{warning}</Notice>
    <Problem error={error} />
    {children}
  </Screen>
);
