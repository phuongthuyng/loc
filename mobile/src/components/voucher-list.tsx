import { View } from "react-native";
import { Button } from "@/components/button";
import { CircleX, Coffee, ReceiptText, Smartphone, Ticket } from "@/components/icons";
import { Screen } from "@/components/screen";
import { Card, Choice, Empty } from "@/components/ui";
import type { Voucher } from "@/lib/types";

export const VOUCHER_ICONS = { BILL: ReceiptText, PHONE_TOP_UP: Smartphone, SHOP: Coffee };

type Props = { vouchers: Voucher[]; value: Voucher | null; onChange: (voucher: Voucher | null) => void; onClose: () => void };

/** Takes the place of the screen that needs a voucher until one is chosen. */
export const VoucherList = ({ vouchers, value, onChange, onClose }: Props) => (
  <Screen title="Chọn mã giảm giá" onBack={onClose} footer={<Button onPress={onClose}>Xong</Button>}>
    {!vouchers.length ? <Card><Empty Icon={Ticket} title="Chưa có mã dùng được">Khoản này chưa đủ điều kiện, hoặc bạn đã dùng hết mã trong tháng.</Empty></Card> : (
      <View role="radiogroup" aria-label="Mã giảm giá" style={{ gap: 12 }}>
        {vouchers.map((v) => <Choice key={v.code} Icon={VOUCHER_ICONS[v.scope]} title={v.title} text={v.description} checked={value?.code === v.code} onPress={() => onChange(v)} />)}
        <Choice Icon={CircleX} title="Không dùng mã" checked={!value} onPress={() => onChange(null)} />
      </View>
    )}
  </Screen>
);
