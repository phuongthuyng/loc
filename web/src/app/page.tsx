import { Bell, Check, Menu, ScanFace, Snowflake } from "lucide-react";
import Image, { type StaticImageData } from "next/image";
import Link from "next/link";
import type { ReactNode } from "react";
import { Leaves, Logo } from "@/components/brand";
import { Qr } from "@/components/qr";
import { ButtonLink } from "@/components/ui";
import group from "../../public/landing/group.png";
import home from "../../public/landing/home.png";
import jars from "../../public/landing/jars.png";
import scan from "../../public/landing/scan.png";
import warning from "../../public/landing/warning.png";

const LINKS = [["#features", "Cá nhân"], ["#shops", "Chủ shop"], ["#security", "Bảo mật"], ["#fees", "Biểu phí"]] as const;

const SECURITY = [
  { Icon: ScanFace, title: "Khuôn mặt cho giao dịch lớn", soon: true, text: "Chuyển trên 10 triệu đồng luôn cần xác thực khuôn mặt, đúng quy định của Ngân hàng Nhà nước." },
  { Icon: Snowflake, title: "Đóng băng thẻ trong một chạm", soon: false, text: "Để quên thẻ, đóng băng ngay. Tìm thấy rồi thì mở lại, không cần gọi tổng đài." },
  { Icon: Bell, title: "Báo ngay khi có đăng nhập lạ", soon: true, text: "Thiết bị mới phải được bạn duyệt trên điện thoại đang dùng." },
];

const FEES = [
  ["Mở và duy trì tài khoản", "0đ"],
  ["Chuyển tiền trong nước 24/7", "0đ"],
  ["Rút tiền tại ATM ngân hàng khác", "0đ cho 5 lần đầu mỗi tháng"],
  ["Phát hành thẻ ghi nợ", "0đ thẻ số, 49.000đ thẻ cứng"],
  ["Thanh toán nước ngoài", "2% giá trị giao dịch", "soon"],
  ["Chuyển tiền ra nước ngoài", "150.000đ mỗi lần", "soon"],
  ["Trả sau chia 3 hoặc 6 kỳ", "1% giá trị đơn mỗi kỳ", "soon"],
  ["Cổng thanh toán cho shop", "0,8% mỗi giao dịch"],
];

const wrap = "mx-auto max-w-[1360px] px-5 sm:px-10";

export default function Landing() {
  return (
    <>
      <header className="relative z-10 bg-white">
        <div className={`${wrap} flex min-h-16 items-center justify-between gap-6 lg:min-h-20`}>
          <Logo />
          <nav aria-label="Chính" className="flex gap-8 text-sm font-medium text-ink-2 max-lg:hidden">
            {LINKS.map(([href, name]) => <a key={href} href={href} className="hover:text-brand">{name}</a>)}
          </nav>
          <div className="flex gap-3 max-lg:hidden">
            <ButtonLink href="/login" variant="outline">Đăng nhập</ButtonLink>
            <ButtonLink href="/register">Mở tài khoản</ButtonLink>
          </div>
          <details className="group lg:hidden">
            <summary aria-label="Menu" className="list-none p-2 [&::-webkit-details-marker]:hidden"><Menu aria-hidden /></summary>
            <nav aria-label="Chính" className="absolute inset-x-0 top-full grid gap-1 border-t border-line bg-white p-5 font-semibold shadow-raised">
              {LINKS.map(([href, name]) => <a key={href} href={href} className="py-2.5">{name}</a>)}
              <Link href="/login" className="py-2.5 text-brand">Đăng nhập</Link>
            </nav>
          </details>
        </div>
      </header>

      <main>
        <section className="relative overflow-hidden bg-brand text-white">
          <Leaves accent className="top-[-80px] h-[900px] max-lg:top-[300px] max-lg:right-[-120px] max-lg:h-[520px] lg:left-[calc(50%+112px)]" />
          <div className={`${wrap} relative grid lg:min-h-[700px] lg:grid-cols-2`}>
            <div className="self-center py-10 lg:py-20">
              <h1 className="text-display font-bold tracking-tight lg:text-hero">Tiền vào nhẹ,<br />tiền ra rõ.</h1>
              <p className="mt-5 max-w-[540px] text-base lg:text-lg">Chuyển tiền miễn phí, mở thẻ ảo, gửi tiết kiệm và để dành từng khoản nhỏ. Mở tài khoản trong một phút.</p>
              <div className="mt-8 flex flex-wrap gap-3">
                <ButtonLink href="/register" variant="accent" size="lg" className="max-sm:w-full">Mở tài khoản</ButtonLink>
                <ButtonLink href="#shops" variant="soft" size="lg" className="max-sm:w-full">Dành cho chủ shop</ButtonLink>
              </div>
            </div>
            <Phone image={home} alt="Màn hình chính của Lộc trên điện thoại" eager className="mx-auto mb-[-60px] h-[440px] w-[300px] self-end lg:h-[640px] lg:w-[336px]" />
          </div>
        </section>

        <section id="features" className={`${wrap} grid gap-6 py-12 md:grid-cols-2 xl:grid-cols-[504fr_224fr_504fr] lg:py-24`}>
          <Feature className="bg-brand-soft xl:col-span-2" wide title="Chặn lừa đảo trước khi tiền đi" soon image={warning} alt="Cảnh báo có dấu hiệu lừa đảo">Lộc so người nhận và số tiền với thói quen của bạn. Thấy bất thường, giao dịch dừng lại và nói rõ lý do.</Feature>
          <Feature className="bg-accent text-on-accent" title="Quét mọi mã VietQR" soon image={scan} alt="Màn hình quét mã QR">Từ quán cà phê đến tạp hoá đầu ngõ.</Feature>
          <Feature className="bg-subtle" title="Để dành từng khoản nhỏ" image={jars} alt="Các hũ để dành">Tiền lẻ sau mỗi lần chi tự vào hũ.</Feature>
          <Feature className="bg-brand text-white xl:col-span-2" wide title="Chia tiền nhóm, không ngại nhắc" soon image={group} alt="Nhóm chia tiền chuyến đi">Ghi khoản chi một lần, Lộc tính ai nợ ai và nhắc giúp bạn.</Feature>
        </section>

        <section id="security" className="bg-page">
          <div className={`${wrap} grid gap-10 py-12 lg:grid-cols-[1fr_684px] lg:py-24`}>
            <h2 className="max-w-[500px] text-h1 font-bold tracking-tight lg:text-display">Ba lớp canh tiền cho bạn</h2>
            <ul className="space-y-8">
              {SECURITY.map(({ Icon, title, soon, text }) => (
                <li key={title} className="flex gap-5">
                  <span className="grid size-11 shrink-0 place-items-center rounded-md bg-brand-soft text-brand"><Icon size={22} aria-hidden /></span>
                  <div><h3 className="text-h3 font-semibold">{title} {soon && <Soon />}</h3><p className="mt-1 text-ink-2">{text}</p></div>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section id="fees" className={`${wrap} grid gap-8 py-12 lg:grid-cols-[1fr_640px] xl:grid-cols-[1fr_784px] lg:py-24`}>
          <div><h2 className="text-h1 font-bold tracking-tight lg:text-display">Biểu phí</h2><p className="mt-3 max-w-[400px] text-ink-2">Mọi khoản phí đều hiện trước khi bạn bấm xác nhận.</p></div>
          <dl>
            {FEES.map(([name, fee, soon]) => (
              <div key={name} className="flex justify-between gap-x-6 border-b border-subtle py-3.5 max-sm:flex-col sm:py-5"><dt className="text-ink-2">{name} {soon && <Soon className="bg-brand-soft" />}</dt><dd className="font-semibold">{fee}</dd></div>
            ))}
          </dl>
        </section>

        <section id="shops" className={`${wrap} pb-12 lg:pb-20`}>
          <div className="grid items-center gap-10 rounded-xl bg-accent p-6 text-on-accent sm:p-16 lg:grid-cols-[1fr_340px]">
            <div>
              <h2 className="max-w-[560px] text-h1 font-bold tracking-tight lg:text-display">Bán hàng thì nhận tiền bằng Lộc</h2>
              <ul className="mt-6 space-y-3">
                {["Một API cho đơn hàng, hoàn tiền và webhook", "Tiền về tài khoản mỗi ngày", "Tự đối soát với sao kê ngân hàng"].map((text) => <li key={text} className="flex gap-3"><Check size={22} aria-hidden className="mt-0.5 shrink-0" />{text}</li>)}
              </ul>
              <p className="mt-6 text-sm">Cổng thanh toán đã chạy qua API. Trang quản lý dành cho chủ shop <Soon /></p>
            </div>
            <div className="rounded-xl bg-white p-8 text-center shadow-raised max-lg:mx-auto max-lg:max-w-[340px]">
              <Qr content="LOC-DEMO-GOM-BAT-NHO" className="mx-auto max-w-[232px]" />
              <p className="mt-5 font-semibold">Gốm Bát Nhỏ</p><p className="mt-1 text-sm">Mã minh hoạ</p>
            </div>
          </div>
        </section>
      </main>

      <footer className="bg-brand-strong text-white">
        <div className={`${wrap} py-12 lg:py-16`}>
          <div className="flex flex-wrap justify-between gap-8">
            <Logo onBrand />
            <nav aria-label="Cuối trang" className="flex flex-wrap gap-x-8 gap-y-3 text-sm text-on-brand-muted">
              {LINKS.map(([href, name]) => <a key={href} href={href} className="hover:text-white">{name}</a>)}
              <Link href="/login" className="hover:text-white">Đăng nhập</Link>
            </nav>
          </div>
          <p className="mt-10 text-caption text-on-brand-muted">Lộc là sản phẩm concept làm cho portfolio, không cung cấp dịch vụ tài chính thật.</p>
        </div>
      </footer>
    </>
  );
}

const Soon = ({ className = "bg-white" }) => <span className={`${className} inline-block rounded-sm px-2 py-0.5 align-middle text-caption font-semibold whitespace-nowrap text-brand`}>Sắp có</span>;

function Phone({ image, alt, className, eager }: { image: StaticImageData; alt: string; className: string; eager?: boolean }) {
  return (
    <div className={`overflow-hidden rounded-t-[42px] bg-ink p-2 pb-0 ${className}`}>
      <Image src={image} alt={alt} sizes="336px" loading={eager ? "eager" : "lazy"} className="w-full rounded-t-[34px]" />
    </div>
  );
}

function Feature({ title, soon, wide, image, alt, className, children }: { title: string; soon?: boolean; wide?: boolean; image: StaticImageData; alt: string; className: string; children: ReactNode }) {
  return (
    <article className={`grid grid-cols-1 overflow-hidden rounded-xl xl:h-[520px] p-6 pb-0 sm:p-10 sm:pb-0 ${wide ? "max-xl:grid-rows-[auto_1fr] xl:grid-cols-[minmax(0,1fr)_328px] xl:gap-10" : "grid-rows-[auto_1fr]"} ${className}`}>
      <div className={wide ? "xl:self-center" : ""}>
        <h2 className="text-h2 font-bold tracking-tight xl:text-h1">{title}</h2>
        <p className="mt-2 opacity-90">{children}</p>
        {soon && <p className="mt-3"><Soon /></p>}
      </div>
      <Phone image={image} alt={alt} className="mx-auto mt-6 w-[295px] max-w-full self-end" />
    </article>
  );
}
