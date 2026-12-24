const field = (id: string, value: string) => id + String(value.length).padStart(2, "0") + value;

/** CRC-16/CCITT-FALSE, as the format requires. */
export function crc(text: string): string {
  let value = 0xffff;
  for (const char of text) {
    value ^= char.charCodeAt(0) << 8;
    for (let i = 0; i < 8; i++) value = value & 0x8000 ? ((value << 1) ^ 0x1021) & 0xffff : (value << 1) & 0xffff;
  }
  return value.toString(16).toUpperCase().padStart(4, "0");
}

/** Not a real bank, so a real banking app cannot send money to this code. */
const SIMULATED_BANK = "999999";

/** A VietQR code that can be used many times and leaves the amount to the payer. */
export function accountQr(accountNo: string): string {
  const receiver = field("00", SIMULATED_BANK) + field("01", accountNo);
  const text = field("00", "01") + field("01", "11")
    + field("38", field("00", "A000000727") + field("01", receiver) + field("02", "QRIBFTTA"))
    + field("53", "704") + field("58", "VN") + "6304";
  return text + crc(text);
}
