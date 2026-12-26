import { createBrowserRouter, Outlet, RouterProvider } from "react-router";
import { SWRConfig } from "swr";
import { Page, Shell } from "@/components/shell";
import { ButtonLink, ToastProvider } from "@/components/ui";
import type { ApiError } from "@/lib/api";
import { SignedIn } from "@/lib/session";
import { ApprovalsPage } from "@/pages/approvals";
import { AuditPage } from "@/pages/audit";
import { CustomerPage, CustomersPage } from "@/pages/customers";
import { DisputePage, DisputesPage } from "@/pages/disputes";
import { JournalPage } from "@/pages/journal";
import { MembersPage } from "@/pages/members";
import { MerchantsPage } from "@/pages/merchants";
import { OverviewPage } from "@/pages/overview";
import { PayoutPage, PayoutsPage } from "@/pages/payouts";
import { ReconciliationPage } from "@/pages/reconciliation";
import { ReviewsPage } from "@/pages/reviews";
import { SetupPage } from "@/pages/setup";
import { SignInPage } from "@/pages/sign-in";
import { TransfersPage } from "@/pages/transfers";
import { WebhooksPage } from "@/pages/webhooks";

const NotFound = () => (
  <Page title="Không có trang này"><ButtonLink to="/">Về tổng quan</ButtonLink></Page>
);

const router = createBrowserRouter([
  { path: "/sign-in", element: <SignInPage /> },
  { path: "/setup", element: <SetupPage /> },
  {
    element: <SignedIn><Shell><Outlet /></Shell></SignedIn>,
    children: [
      { path: "/", element: <OverviewPage /> },
      { path: "/reviews/:kind?/:id?", element: <ReviewsPage /> },
      { path: "/customers", element: <CustomersPage /> },
      { path: "/customers/:id", element: <CustomerPage /> },
      { path: "/merchants/:id?", element: <MerchantsPage /> },
      { path: "/merchants/payouts", element: <PayoutsPage /> },
      { path: "/merchants/payouts/:id", element: <PayoutPage /> },
      { path: "/merchants/webhooks", element: <WebhooksPage /> },
      { path: "/transfers/:reference?", element: <TransfersPage /> },
      { path: "/journal/:id?", element: <JournalPage /> },
      { path: "/disputes", element: <DisputesPage /> },
      { path: "/disputes/:id", element: <DisputePage /> },
      { path: "/approvals/:id?", element: <ApprovalsPage /> },
      { path: "/reconciliation/:id?", element: <ReconciliationPage /> },
      { path: "/audit/:id?", element: <AuditPage /> },
      { path: "/members", element: <MembersPage /> },
      { path: "*", element: <NotFound /> },
    ],
  },
]);

/** What the API refused will be refused again, so only a lost connection is worth another try. */
const shouldRetryOnError = (error: ApiError) => error.status === 0 || error.status >= 500;

export const App = () => (
  <SWRConfig value={{ shouldRetryOnError, errorRetryCount: 3 }}>
    <ToastProvider><RouterProvider router={router} /></ToastProvider>
  </SWRConfig>
);
