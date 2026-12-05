"use client";

export default function OfficersError({ reset }: { reset: () => void }) {
  return (
    <section className="card">
      <h1>Could not load sales officers</h1>
      <p>Check the Cosmo Stock Management API connection and try again.</p>
      <button className="primary" onClick={reset}>Try again</button>
    </section>
  );
}
