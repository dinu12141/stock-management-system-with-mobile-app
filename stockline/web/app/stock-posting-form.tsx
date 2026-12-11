"use client";

import { useActionState, useState, useTransition } from "react";
import { createCategoryAction, createProductAction, createUnitAction, deleteUnitAction, postStock } from "./actions";

export type StockProduct = { sku: string; name: string; packSize: number; unitName?: string; available: number };
export type StockDestination = { id: string; name: string; detail?: string };
export type StockUnit = { id: string; name: string };
type Row = { id: number; sku: string; quantity: string; unit: string };

const emptyRow = (id: number): Row => ({ id, sku: "", quantity: "", unit: "carton" });
const pieces = (quantity: number) => `${quantity.toLocaleString("en-LK")} pcs`;

export function StockPostingForm({ id, products: initialProducts, officerStocks, destinations, units: initialUnits, categories: initialCategories = [], transfer = false }: {
  id: string;
  products: StockProduct[];
  officerStocks?: Record<string, StockProduct[]>;
  destinations: StockDestination[];
  units?: StockUnit[];
  categories?: string[];
  transfer?: boolean;
}) {
  const [state, action, pending] = useActionState(postStock, { error: "" });
  const [products, setProducts] = useState(initialProducts);
  const [unitsList, setUnitsList] = useState<StockUnit[]>(
    initialUnits && initialUnits.length ? initialUnits : [{ id: "carton", name: "Carton" }, { id: "piece", name: "Piece" }],
  );
  const [categoriesList, setCategoriesList] = useState<string[]>(initialCategories);
  const [rows, setRows] = useState([emptyRow(1)]);
  const [nextRow, setNextRow] = useState(2);
  const [destination, setDestination] = useState(transfer ? "" : "warehouse");
  const [transferMode, setTransferMode] = useState<"transfer" | "return_to_warehouse">("transfer");
  const [reason, setReason] = useState("opening");
  const [note, setNote] = useState("");

  // Quick-add modals/panels for SKU, Category & Unit
  const [addingSkuForRow, setAddingSkuForRow] = useState<number | null>(null);
  const [newSku, setNewSku] = useState("");
  const [newName, setNewName] = useState("");
  const [newCategory, setNewCategory] = useState(initialCategories[0] ?? "");
  const [addingCatInline, setAddingCatInline] = useState(false);
  const [newCatName, setNewCatName] = useState("");
  const [newPackSize, setNewPackSize] = useState("1");
  const [newPrice, setNewPrice] = useState("");
  const [addingUnitForRow, setAddingUnitForRow] = useState<number | null>(null);
  const [newUnitName, setNewUnitName] = useState("");
  const [quickError, setQuickError] = useState("");
  const [quickBusy, startQuickTransition] = useTransition();

  const isReturnToWarehouse = transfer && transferMode === "return_to_warehouse";
  const activeProducts = isReturnToWarehouse
    ? (destination ? (officerStocks?.[destination] ?? []) : [])
    : products;

  const selected = destinations.find((option) => option.id === destination);
  const review = rows.map((row) => {
    const product = activeProducts.find(({ sku }) => sku === row.sku);
    const quantity = Number(row.quantity);
    const units = quantity * (row.unit === "piece" ? 1 : product?.packSize ?? 0);
    return { row, product, units, valid: product && Number.isInteger(units) && units > 0 &&
      units <= 2147483647 && (!transfer || units <= product.available) };
  });
  const skuCount = new Set(rows.map(({ sku }) => sku).filter(Boolean)).size;
  const total = review.reduce((sum, row) => sum + row.units, 0);
  const valid = (!transfer && destination === "warehouse" || selected) &&
    skuCount === rows.length && review.every((row) => row.valid);

  function updateRow(id: number, changes: Partial<Row>) {
    setRows((previous) => previous.map((row) => row.id === id ? { ...row, ...changes } : row));
  }

  return (
    <form action={action} className="transfer-form">
      <input type="hidden" name="id" value={id} />
      <input type="hidden" name="kind" value={transfer ? transferMode : reason} />
      <input type="hidden" name="destination" value={destination === "warehouse" ? "" : destination} />
      <fieldset className="stock-posting-fields" disabled={pending}>
        <div className="transfer-header">
          <section className="card">
            <h2>{transfer ? (isReturnToWarehouse ? "Return stock to warehouse" : "New transfer") : "Stock entry"}</h2>
            <p className="hint">{transfer ? (isReturnToWarehouse ? "Move unsold stock from a sales officer’s mobile app back into Main Warehouse." : "Select the destination, then review the quantities.") : "Every posting records the user, time, reason and quantity."}</p>
            {transfer && (
              <div className="inline-control-row" style={{ marginTop: "0.75rem", marginBottom: "0.25rem" }}>
                <button
                  type="button"
                  className={transferMode === "transfer" ? "primary btn-compact" : "secondary btn-compact"}
                  onClick={() => {
                    setTransferMode("transfer");
                    setRows([emptyRow(1)]);
                    setNextRow(2);
                  }}
                >
                  Main Warehouse → Sales Officer
                </button>
                <button
                  type="button"
                  className={transferMode === "return_to_warehouse" ? "primary btn-compact" : "secondary btn-compact"}
                  onClick={() => {
                    setTransferMode("return_to_warehouse");
                    setRows([emptyRow(1)]);
                    setNextRow(2);
                  }}
                >
                  Sales Officer → Main Warehouse
                </button>
              </div>
            )}
            <div className="form-grid">
              {transfer && !isReturnToWarehouse && <label>Source<input readOnly value="Main Warehouse" /></label>}
              <label>{transfer ? (isReturnToWarehouse ? "From sales officer" : "Sales officer") : "Stock location"}
                <select value={destination} required onChange={(event) => {
                  setDestination(event.target.value);
                  if (isReturnToWarehouse) {
                    setRows([emptyRow(1)]);
                    setNextRow(2);
                  }
                }}>
                  {transfer ? <option value="">Choose a sales officer</option> : <option value="warehouse">Main Warehouse</option>}
                  {destinations.map((option) => <option value={option.id} key={option.id}>
                    {option.detail ? `${option.name} · ${option.detail}` : option.name}
                  </option>)}
                </select>
              </label>
              {isReturnToWarehouse && <label>Destination<input readOnly value="Main Warehouse" /></label>}
              {!transfer && <label>Reason
                <select value={reason} onChange={(event) => setReason(event.target.value)}>
                  <option value="opening">Opening balance</option><option value="addition">Direct stock addition</option>
                </select>
              </label>}
            </div>
            <label>{transfer ? "Note" : "Reference / note"}<input name="note" value={note} maxLength={250} onChange={(event) => setNote(event.target.value)} /></label>
          </section>
          <section className="card">
            <h2>{transfer ? "Transfer summary" : "Posting summary"}</h2>
            <p className="hint">{transfer ? (isReturnToWarehouse ? "Returned stock is removed from the officer’s app on next sync." : "Posted stock appears in the officer’s My stock.") : "Check the location and base units before posting."}</p>
            <dl className="transfer-summary">
              {transfer && <div><dt>From</dt><dd>{isReturnToWarehouse ? (selected?.name ?? "Choose an officer") : "Main Warehouse"}</dd></div>}
              <div><dt>{transfer ? "To" : "Destination"}</dt><dd>{isReturnToWarehouse ? "Main Warehouse" : (selected?.detail ?? selected?.name ?? (transfer ? "Choose an officer" : "Main Warehouse"))}</dd></div>
              {!transfer && <div><dt>Items</dt><dd>{skuCount} SKUs</dd></div>}
              <div><dt>{transfer ? "Total quantity" : "Quantity to add"}</dt><dd>{pieces(total)}</dd></div>
            </dl>
          </section>
        </div>
        <section className="card transfer-items">
          <h2>{transfer ? (isReturnToWarehouse ? "Officer items to return" : "Transfer items") : "Stock items"}</h2>
          <div className="table-wrap">
            <table>
              <thead><tr><th>Product</th><th>{transfer ? (isReturnToWarehouse ? "Available with officer" : "Available at source") : "SKU"}</th><th>Quantity</th><th>{transfer ? "Pack size" : "Unit"}</th><th>{transfer ? "Move qty" : "Base units"}</th><th><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>{review.map(({ row, product, units }, index) => (
                <tr key={row.id}>
                  <td>
                    <div className="inline-control-row">
                      <select name="sku" aria-label={`Product ${index + 1}`} required value={row.sku} onChange={(event) => updateRow(row.id, { sku: event.target.value })}>
                        <option value="">Choose a product</option>
                        {activeProducts.map((option) => <option key={option.sku} value={option.sku} disabled={rows.some((other) => other.id !== row.id && other.sku === option.sku)}>{option.name} · {option.sku}</option>)}
                      </select>
                      {!transfer && (
                        <button
                          type="button"
                          className="secondary icon-square-btn"
                          title="Add new SKU / item"
                          aria-label="Add new SKU"
                          onClick={() => {
                            setAddingSkuForRow(addingSkuForRow === row.id ? null : row.id);
                            setAddingUnitForRow(null);
                            setQuickError("");
                          }}
                        >
                          ＋
                        </button>
                      )}
                    </div>
                  </td>
                  <td>{product ? (transfer ? pieces(product.available) : product.sku) : "—"}</td>
                  <td><input name="quantity" aria-label={`Quantity ${index + 1}`} type="number" required min={1} step={1} value={row.quantity} onChange={(event) => updateRow(row.id, { quantity: event.target.value })} /></td>
                  <td>
                    <div className="inline-control-row">
                      <select name="unit" aria-label={`Unit ${index + 1}`} value={row.unit} onChange={(event) => updateRow(row.id, { unit: event.target.value })}>
                        {unitsList.map((u) => (
                          <option key={u.id} value={u.id}>
                            {u.name}{u.id !== "piece" && product ? ` × ${product.packSize}` : ""}
                          </option>
                        ))}
                      </select>
                      {!transfer && (
                        <>
                          <button
                            type="button"
                            className="secondary icon-square-btn"
                            title="Add new unit"
                            aria-label="Add new unit"
                            onClick={() => {
                              setAddingUnitForRow(addingUnitForRow === row.id ? null : row.id);
                              setAddingSkuForRow(null);
                              setQuickError("");
                            }}
                          >
                            ＋
                          </button>
                          {row.unit !== "carton" && row.unit !== "piece" && (
                            <button
                              type="button"
                              className="secondary icon-square-btn danger-outline"
                              title="Remove custom unit"
                              aria-label="Remove custom unit"
                              disabled={quickBusy}
                              onClick={() => {
                                setQuickError("");
                                startQuickTransition(async () => {
                                  const res = await deleteUnitAction(row.unit);
                                  if (res.error) setQuickError(res.error);
                                  else {
                                    setUnitsList((prev) => prev.filter((u) => u.id !== row.unit));
                                    updateRow(row.id, { unit: "carton" });
                                  }
                                });
                              }}
                            >
                              ×
                            </button>
                          )}
                        </>
                      )}
                    </div>
                  </td>
                  <td>{pieces(units)}{transfer && product && units > product.available && <span className="stock-line-error">Exceeds available stock</span>}</td>
                  <td>{rows.length > 1 && <button type="button" className="secondary" aria-label={`Remove item ${index + 1}`} onClick={() => setRows(rows.filter((item) => item.id !== row.id))}>×</button>}</td>
                </tr>
              ))}</tbody>
            </table>
          </div>
        </section>
        {!transfer && addingSkuForRow !== null && (
          <section className="card inline-edit-panel">
            <h3>Add new SKU / product</h3>
            <div className="form-grid">
              <label>SKU *<input value={newSku} onChange={(e) => setNewSku(e.target.value)} placeholder="e.g. JELLY-100" maxLength={60} /></label>
              <label>Item name (සිංහල / English) *<input value={newName} onChange={(e) => setNewName(e.target.value)} placeholder="e.g. ජෙලි 100" maxLength={120} /></label>
              <div>
                <label>Category</label>
                <div className="inline-control-row">
                  <select value={newCategory} onChange={(e) => setNewCategory(e.target.value)}>
                    <option value="">No category</option>
                    {categoriesList.map((cat) => <option key={cat} value={cat}>{cat}</option>)}
                  </select>
                  <button
                    type="button"
                    className="secondary icon-square-btn"
                    title="Add new category"
                    onClick={() => setAddingCatInline((v) => !v)}
                  >
                    ＋
                  </button>
                </div>
                {addingCatInline && (
                  <div className="inline-add-box">
                    <input value={newCatName} onChange={(e) => setNewCatName(e.target.value)} placeholder="New category" maxLength={80} />
                    <button
                      type="button"
                      className="primary btn-compact"
                      disabled={quickBusy || !newCatName.trim()}
                      onClick={() => {
                        setQuickError("");
                        startQuickTransition(async () => {
                          const res = await createCategoryAction(newCatName.trim());
                          if (res.error) setQuickError(res.error);
                          else if (res.category) {
                            const createdName = res.category.name;
                            setCategoriesList((prev) => prev.includes(createdName) ? prev : [...prev, createdName].sort());
                            setNewCategory(createdName);
                            setNewCatName("");
                            setAddingCatInline(false);
                          }
                        });
                      }}
                    >
                      Add
                    </button>
                  </div>
                )}
              </div>
              <label>Pack size (pcs per unit) *<input type="number" min={1} value={newPackSize} onChange={(e) => setNewPackSize(e.target.value)} /></label>
              <label>Selling price (LKR, optional)<input value={newPrice} onChange={(e) => setNewPrice(e.target.value)} placeholder="e.g. 10.00" /></label>
            </div>
            <div className="form-controls">
              <button type="button" className="secondary btn-compact" onClick={() => setAddingSkuForRow(null)}>Cancel</button>
              <button
                type="button"
                className="primary btn-compact"
                disabled={quickBusy || !newSku.trim() || !newName.trim()}
                onClick={() => {
                  const targetRowId = addingSkuForRow;
                  setQuickError("");
                  startQuickTransition(async () => {
                    const res = await createProductAction({
                      sku: newSku.trim(),
                      name: newName.trim(),
                      category: newCategory.trim(),
                      unitName: "Carton",
                      packSize: Math.max(1, Math.trunc(Number(newPackSize) || 1)),
                      price: newPrice,
                      available: 0,
                    });
                    if (res.error) setQuickError(res.error);
                    else if (res.product) {
                      setProducts((prev) => [...prev, res.product!].sort((a, b) => a.name.localeCompare(b.name)));
                      updateRow(targetRowId, { sku: res.product.sku });
                      setNewSku("");
                      setNewName("");
                      setNewPrice("");
                      setAddingSkuForRow(null);
                    }
                  });
                }}
              >
                {quickBusy ? "Saving…" : "Save & select SKU"}
              </button>
            </div>
          </section>
        )}
        {!transfer && addingUnitForRow !== null && (
          <section className="card inline-edit-panel">
            <h3>Add custom unit</h3>
            <div className="inline-add-box">
              <input value={newUnitName} onChange={(e) => setNewUnitName(e.target.value)} placeholder="e.g. Tin, Jar, Dozen" maxLength={40} />
              <button type="button" className="secondary btn-compact" onClick={() => setAddingUnitForRow(null)}>Cancel</button>
              <button
                type="button"
                className="primary btn-compact"
                disabled={quickBusy || !newUnitName.trim()}
                onClick={() => {
                  const targetRowId = addingUnitForRow;
                  setQuickError("");
                  startQuickTransition(async () => {
                    const res = await createUnitAction(newUnitName.trim());
                    if (res.error) setQuickError(res.error);
                    else if (res.unit) {
                      setUnitsList((prev) => [...prev, res.unit!].sort((a, b) => a.name.localeCompare(b.name)));
                      updateRow(targetRowId, { unit: res.unit.id });
                      setNewUnitName("");
                      setAddingUnitForRow(null);
                    }
                  });
                }}
              >
                {quickBusy ? "Adding…" : "Save & select unit"}
              </button>
            </div>
          </section>
        )}
        {quickError && <p className="form-message error" role="alert">{quickError}</p>}
        {state.error && <p className="form-message error" role="alert">{state.error}</p>}
        {!activeProducts.length && <p className="hint">{isReturnToWarehouse ? (destination ? "This officer has no field stock available to return." : "Select a sales officer to see their available stock.") : "No catalog products are available."}</p>}
        {transfer && !destinations.length && <p className="hint">Create a sales officer before posting a transfer.</p>}
        <div className="stock-posting-controls">
          <button className="secondary" type="button" disabled={rows.length >= 50 || rows.length >= activeProducts.length} onClick={() => {
            setRows([...rows, emptyRow(nextRow)]);
            setNextRow(nextRow + 1);
          }}>＋ Add item</button>
          <button className="primary" type="submit" disabled={pending || !valid}>{pending ? "Posting…" : isReturnToWarehouse ? "Return to Main Warehouse" : transfer ? "Post transfer" : "Post stock"}</button>
        </div>
      </fieldset>
    </form>
  );
}
