"use client";

export default function OfficersError({ reset }: { reset: () => void }) {
  return (
    <section className="card">
      <h1>Could not load sales officers</h1>
      <p>Check the Stockline connection and try again.</p>
      <button className="primary" onClick={reset}>Try again</button>
    </section>
  );
}
