import { AppProvider, useApp } from "./lib/store";
import { BottomNav, Footer, ScrollPencil, Topbar } from "./components/Shell";
import { CandidateSlipDialog, ReminderDialog, Toast } from "./components/Dialogs";
import { AccountSheet } from "./components/AccountSheet";
import { CareerPage } from "./pages/Career";
import { SavedPage } from "./pages/Saved";
import { BoardPage } from "./pages/Board";
import { NoticePage } from "./pages/Notice";
import { ExamPage } from "./pages/Exam";
import { CalendarPage } from "./pages/Calendar";
import { SourcesPage } from "./pages/Sources";
import { AskAiPage } from "./pages/AskAi";
import { EligibilityPage } from "./pages/Eligibility";
import { SearchPage } from "./pages/Search";
import {
  AboutPage,
  DeleteAccountPage,
  NotFoundPage,
  OptOutPage,
  PrivacyPage,
  StatusPage,
  TermsPage,
} from "./pages/Info";

function Screen() {
  const app = useApp();
  const [first, second] = app.route.segments;

  let page: React.ReactNode;
  switch (first) {
    case undefined:
      page = <BoardPage />;
      break;
    case "notice":
      page = <NoticePage slug={second || ""} />;
      break;
    case "exam":
      page = <ExamPage id={second || ""} />;
      break;
    case "calendar":
      page = <CalendarPage />;
      break;
    case "sources":
      page = <SourcesPage />;
      break;
    case "ask-ai":
      page = <AskAiPage />;
      break;
    case "eligibility":
      page = <EligibilityPage />;
      break;
    case "search":
    case "explore":
      page = <SearchPage />;
      break;
    case "career":
      page = <CareerPage />;
      break;
    case "saved":
    case "account":
      page = <SavedPage />;
      break;
    case "about":
      page = <AboutPage />;
      break;
    case "privacy":
      page = <PrivacyPage />;
      break;
    case "delete-account":
      page = <DeleteAccountPage />;
      break;
    case "terms":
      page = <TermsPage />;
      break;
    case "status":
      page = <StatusPage />;
      break;
    case "opt-out":
      page = <OptOutPage />;
      break;
    default:
      page = <NotFoundPage />;
  }

  return (
    <>
      <a
        href="#main"
        className="skip-link"
        onClick={(e) => {
          e.preventDefault();
          document.getElementById("main")?.focus();
        }}
      >
        Skip to content
      </a>
      <ScrollPencil />
      <Topbar />
      <main id="main" tabIndex={-1} key={`${app.route.path}?${app.route.query.toString()}`}>
        {page}
      </main>
      <Footer />
      <BottomNav />
      <ReminderDialog />
      <CandidateSlipDialog />
      <AccountSheet />
      <Toast />
    </>
  );
}

export default function App() {
  return (
    <AppProvider>
      <Screen />
    </AppProvider>
  );
}
