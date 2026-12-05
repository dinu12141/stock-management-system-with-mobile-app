/* eslint-disable @next/next/no-img-element */
export function Brand() {
  return (
    <span className="brand">
      <span className="brand-mark" aria-hidden="true">
        <img src="/cosmo-icon.png" alt="" width={36} height={36} className="brand-logo-img" />
      </span>
      <span>Cosmo Stock<small>Management</small></span>
    </span>
  );
}
