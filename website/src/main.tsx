import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "./index.css";
import "./styles/site.css";
import "./styles/app.css";
import "./styles/upgrade.css";
import "./styles/polish.css";
import "./styles/live.css";
import App from "./App";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
