"use client";

import { useActionState, useState } from "react";
import { applyCatalogImport } from "../../actions";

type Preview = {
  id: string;
  newItems: number;
  matched: number;
  errors: { row: number; identifier: string; issue: string; action: string }[];
};

function downloadErrors(errors: Preview["errors"]) {
  const csvCell = (value: unknown) => {
    const text = String(value);
    const safe = /^[\s]*[=+@-]|^[\t\r\n]/.test(text) ? "'" + text : text;
    return '"' + safe.replaceAll('"', '""') + '"';
  };
  const rows = [["Row", "SKU / barcode", "Issue", "Action"], ...errors.map(({ row, identifier, issue, action }) =>
    [row, identifier, issue, action])];
  const url = URL.createObjectURL(new Blob([rows.map((row) => row.map(csvCell).join(",")).join("\r\n")], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = "stockline-import-errors.csv";
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function ImportForm() {
  const [preview, setPreview] = useState<Preview>();
  const [filename, setFilename] = useState("");
  const [error, setError] = useState("");
  const [validating, setValidating] = useState(false);
  const [result, apply, importing] = useActionState(applyCatalogImport, { error: "" });
  const validCount = (preview?.newItems ?? 0) + (preview?.matched ?? 0);

  async function validate(file: File) {
    setFilename(file.name);
    setError("");
    setPreview(undefined);
    if (file.size > 5 * 1024 * 1024) {
      setError("Use a file no larger than 5 MB.");
      return;
    }
    setValidating(true);
    const body = new FormData();
    body.set("file", file);
    try {
      const response = await fetch("/catalog/import/preview", { method: "POST", body });
      const result = await response.json();
      if (!response.ok) throw new Error(result.message ?? "Could not validate the file.");
      setPreview(result);
    } catch (error) {
      setError(error instanceof Error ? error.message : "Could not validate the file.");
    } finally {
      setValidating(false);
    }
  }

  return (
    <div className="transfer-form">
      <div className="transfer-header">
        <section className="card">
          <h2>1. Choose file</h2>
          <p className="hint">SKU is the unique key. Format barcode cells as text to keep leading zeroes.</p>
          <div className="import-file">
            <div><strong>{filename || "Choose a CSV or Excel file"}</strong>
              <p className="hint" role="status">{validating ? "Validating file…" : preview ? "File validated" : "Up to 20,000 rows and 5 MB"}</p>
            </div>
            <label className="button secondary import-file-button">
              {filename ? "Replace file" : "Choose file"}
              <input type="file" accept=".csv,.xlsx" disabled={validating || importing} onChange={(event) => {
                const file = event.currentTarget.files?.item(0);
                event.currentTarget.value = "";
                if (file) void validate(file);
              }} />
            </label>
          </div>
          <p className="hint"><code>sku</code>, <code>name</code>, and <code>pack_size</code> are required. <code>barcode</code> and <code>category</code> are optional.</p>
        </section>
        <section className="card">
          <h2>Validation summary</h2>
          <p className="hint">Review valid rows before importing.</p>
          <dl className="transfer-summary">
            <div><dt>New items</dt><dd>{preview?.newItems.toLocaleString() ?? "—"}</dd></div>
            <div><dt>Matched updates</dt><dd>{preview?.matched.toLocaleString() ?? "—"}</dd></div>
            <div><dt>Rows to fix</dt><dd>{preview?.errors.length.toLocaleString() ?? "—"}</dd></div>
          </dl>
        </section>
      </div>
      {error && <p className="form-message error" role="alert">{error}</p>}
      {preview && (
        <>
          <section className="card transfer-items officer-table">
            <h2>Sample rows to fix</h2>
            <div className="table-wrap"><table>
              <thead><tr><th>Row</th><th>SKU / barcode</th><th>Issue</th><th>Action</th></tr></thead>
              <tbody>{preview.errors.slice(0, 10).map((row) => <tr key={row.row}>
                <th scope="row">{row.row}</th><td>{row.identifier || "—"}</td><td>{row.issue}</td><td>{row.action}</td>
              </tr>)}</tbody>
            </table></div>
            <div className="officer-table-footer"><p className="hint">{preview.errors.length ? `${preview.errors.length} rows require review` : "No row errors detected."}</p></div>
          </section>
          {result.error && <p className="form-message error" role="alert">{result.error}</p>}
          <form action={apply} className="stock-posting-controls">
            <input type="hidden" name="id" value={preview.id} />
            <button type="button" disabled={!preview.errors.length} className="secondary" onClick={() => downloadErrors(preview.errors)}>↓ Download error rows</button>
            <button type="submit" disabled={!validCount || importing} className="primary">{importing ? "Importing…" : `↑ Import ${validCount.toLocaleString()} valid rows`}</button>
          </form>
        </>
      )}
      <p className="hint">Opening quantities can be posted through Add stock after catalog import.</p>
    </div>
  );
}
