import { Icon } from "../components/Icon";

export function AskAiPage() {
  return (
    <div className="askai-shell">
      <section className="askai-maintenance" aria-labelledby="maint-h">
        <span className="askai-spark">
          <Icon name="clock" size={24} />
        </span>
        <span className="askai-maint-pill">Scheduled Maintenance</span>
        <h1 id="maint-h">
          Ask AI is currently <span className="hero-serif">under maintenance</span>.
        </h1>
        <p className="askai-sub" style={{ maxWidth: "46ch", margin: "0 auto" }}>
          We&apos;re upgrading our zero-login career assistant. Interactive chat is temporarily
          paused. In the meantime, you can use Career Compass and the Eligibility Engine for
          instant exam and degree guidance.
        </p>
        <div className="askai-maint-actions">
          <a className="btn-cta" href="#/career">
            <Icon name="compass" size={16} /> Open Career Compass
          </a>
          <a className="btn-secondary" href="#/eligibility">
            <Icon name="target" size={16} /> Check Eligibility
          </a>
          <a className="btn-secondary" href="#/sources">
            <Icon name="list" size={16} /> Exam News Feed
          </a>
        </div>
      </section>
    </div>
  );
}
