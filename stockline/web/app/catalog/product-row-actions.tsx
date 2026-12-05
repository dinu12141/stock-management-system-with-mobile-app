"use client";

import { useState, useTransition } from "react";
import {
  createCategoryAction,
  createProductAction,
  createUnitAction,
  deleteProductAction,
  updateProductAction,
} from "../actions";

export type CatalogProduct = {
  sku: string;
  name: string;
  category: string | null;
  packSize: number;
  unitName: string;
  available: number;
  fieldStock: string;
  priceCents: number | null;
};

export type StockUnit = { id: string; name: string };

export function AddNewProductPanel({
  units: initialUnits,
  categories: initialCategories,
}: {
  units: StockUnit[];
  categories: string[];
}) {
  const [open, setOpen] = useState(false);
  const [units, setUnits] = useState(initialUnits);
  const [categories, setCategories] = useState(initialCategories);
  const [sku, setSku] = useState("");
  const [name, setName] = useState("");
  const [category, setCategory] = useState(initialCategories[0] ?? "");
  const [unitName, setUnitName] = useState(initialUnits[0]?.name ?? "Carton");
  const [packSize, setPackSize] = useState("1");
  const [available, setAvailable] = useState("0");
  const [price, setPrice] = useState("");
  const [addingUnit, setAddingUnit] = useState(false);
  const [newUnitName, setNewUnitName] = useState("");
  const [addingCategory, setAddingCategory] = useState(false);
  const [newCategoryName, setNewCategoryName] = useState("");
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="new-product-wrapper">
      <button
        type="button"
        className="secondary"
        onClick={() => {
          setOpen((v) => !v);
          setError("");
        }}
      >
        {open ? "Close new item" : "＋ Add new item / SKU"}
      </button>

      {open && (
        <div className="card inline-edit-panel">
          <h3>Create new catalog item</h3>
          <div className="form-grid">
            <label>
              SKU *
              <input
                value={sku}
                onChange={(e) => setSku(e.target.value)}
                placeholder="e.g. JELLY-100"
                maxLength={60}
              />
            </label>
            <label>
              Item name (සිංහල / English) *
              <input
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. ජෙලි 100"
                maxLength={120}
              />
            </label>
            <div>
              <label>Category</label>
              <div className="inline-control-row">
                <select value={category} onChange={(e) => setCategory(e.target.value)}>
                  <option value="">No category</option>
                  {categories.map((cat) => (
                    <option key={cat} value={cat}>{cat}</option>
                  ))}
                </select>
                <button
                  type="button"
                  className="secondary icon-square-btn"
                  title="Add new category"
                  aria-label="Add new category"
                  onClick={() => setAddingCategory((v) => !v)}
                >
                  ＋
                </button>
              </div>
              {addingCategory && (
                <div className="inline-add-box">
                  <input
                    value={newCategoryName}
                    onChange={(e) => setNewCategoryName(e.target.value)}
                    placeholder="New category"
                    maxLength={80}
                  />
                  <button
                    type="button"
                    className="primary btn-compact"
                    disabled={pending || !newCategoryName.trim()}
                    onClick={() => {
                      startTransition(async () => {
                        const res = await createCategoryAction(newCategoryName.trim());
                        if (res.error) setError(res.error);
                        else if (res.category) {
                          const createdName = res.category.name;
                          setCategories((prev) => prev.includes(createdName) ? prev : [...prev, createdName].sort());
                          setCategory(createdName);
                          setNewCategoryName("");
                          setAddingCategory(false);
                        }
                      });
                    }}
                  >
                    Add
                  </button>
                </div>
              )}
            </div>
            <div>
              <label>Unit</label>
              <div className="inline-control-row">
                <select value={unitName} onChange={(e) => setUnitName(e.target.value)}>
                  {units.map((u) => (
                    <option key={u.id} value={u.name}>{u.name}</option>
                  ))}
                </select>
                <button
                  type="button"
                  className="secondary icon-square-btn"
                  title="Add custom unit"
                  onClick={() => setAddingUnit((v) => !v)}
                >
                  ＋
                </button>
              </div>
              {addingUnit && (
                <div className="inline-add-box">
                  <input
                    value={newUnitName}
                    onChange={(e) => setNewUnitName(e.target.value)}
                    placeholder="New unit (e.g. Tin)"
                    maxLength={40}
                  />
                  <button
                    type="button"
                    className="primary btn-compact"
                    disabled={pending || !newUnitName.trim()}
                    onClick={() => {
                      startTransition(async () => {
                        const res = await createUnitAction(newUnitName.trim());
                        if (res.error) setError(res.error);
                        else if (res.unit) {
                          setUnits((prev) => [...prev, res.unit!].sort((a, b) => a.name.localeCompare(b.name)));
                          setUnitName(res.unit.name);
                          setNewUnitName("");
                          setAddingUnit(false);
                        }
                      });
                    }}
                  >
                    Add
                  </button>
                </div>
              )}
            </div>
            <label>
              Pack size (pcs per unit) *
              <input
                type="number"
                min={1}
                value={packSize}
                onChange={(e) => setPackSize(e.target.value)}
              />
            </label>
            <label>
              Opening warehouse stock (pcs)
              <input
                type="number"
                min={0}
                value={available}
                onChange={(e) => setAvailable(e.target.value)}
              />
            </label>
            <label>
              Selling price (LKR, optional)
              <input
                value={price}
                onChange={(e) => setPrice(e.target.value)}
                placeholder="e.g. 10.00"
              />
            </label>
          </div>
          {error && <p className="stock-line-error">{error}</p>}
          <div className="form-controls">
            <button type="button" className="secondary" onClick={() => setOpen(false)}>Cancel</button>
            <button
              type="button"
              className="primary"
              disabled={pending || !sku.trim() || !name.trim()}
              onClick={() => {
                setError("");
                startTransition(async () => {
                  const res = await createProductAction({
                    sku: sku.trim(),
                    name: name.trim(),
                    category: category.trim(),
                    unitName,
                    packSize: Math.max(1, Math.trunc(Number(packSize) || 1)),
                    available: Math.max(0, Math.trunc(Number(available) || 0)),
                    price,
                  });
                  if (res.error) setError(res.error);
                  else {
                    setSku("");
                    setName("");
                    setPrice("");
                    setAvailable("0");
                    setOpen(false);
                  }
                });
              }}
            >
              {pending ? "Saving…" : "Save item"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

export function ProductRowActions({
  product,
  units: initialUnits,
  categories: initialCategories,
}: {
  product: CatalogProduct;
  units: StockUnit[];
  categories: string[];
}) {
  const [editing, setEditing] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [units, setUnits] = useState(initialUnits);
  const [categories, setCategories] = useState(initialCategories);
  const [name, setName] = useState(product.name);
  const [category, setCategory] = useState(product.category ?? "");
  const [unitName, setUnitName] = useState(product.unitName || "Carton");
  const [packSize, setPackSize] = useState(String(product.packSize));
  const [available, setAvailable] = useState(String(product.available));
  const [price, setPrice] = useState(
    product.priceCents !== null ? (product.priceCents / 100).toFixed(2) : "",
  );
  const [addingUnit, setAddingUnit] = useState(false);
  const [newUnitName, setNewUnitName] = useState("");
  const [addingCategory, setAddingCategory] = useState(false);
  const [newCategoryName, setNewCategoryName] = useState("");
  const [error, setError] = useState("");
  const [pending, startTransition] = useTransition();

  return (
    <div className="product-actions-cell">
      <div className="inline-control-row">
        <button
          type="button"
          className="secondary btn-compact"
          disabled={pending}
          onClick={() => {
            setEditing((v) => !v);
            setConfirmDelete(false);
            setError("");
          }}
        >
          {editing ? "Close" : "Edit"}
        </button>

        {!confirmDelete ? (
          <button
            type="button"
            className="secondary btn-compact danger-outline"
            disabled={pending}
            onClick={() => {
              setConfirmDelete(true);
              setEditing(false);
              setError("");
            }}
          >
            Delete
          </button>
        ) : (
          <>
            <button
              type="button"
              className="primary btn-compact danger-fill"
              disabled={pending}
              onClick={() => {
                setError("");
                startTransition(async () => {
                  const res = await deleteProductAction(product.sku);
                  if (res.error) {
                    setError(res.error);
                    setConfirmDelete(false);
                  }
                });
              }}
            >
              {pending ? "…" : "Confirm"}
            </button>
            <button
              type="button"
              className="secondary btn-compact"
              disabled={pending}
              onClick={() => setConfirmDelete(false)}
            >
              Cancel
            </button>
          </>
        )}
      </div>

      {editing && (
        <div className="card inline-edit-panel">
          <div className="form-grid">
            <label>
              Item name *
              <input value={name} onChange={(e) => setName(e.target.value)} maxLength={120} />
            </label>
            <div>
              <label>Category</label>
              <div className="inline-control-row">
                <select value={category} onChange={(e) => setCategory(e.target.value)}>
                  <option value="">No category</option>
                  {category && !categories.includes(category) && (
                    <option value={category}>{category}</option>
                  )}
                  {categories.map((cat) => (
                    <option key={cat} value={cat}>{cat}</option>
                  ))}
                </select>
                <button
                  type="button"
                  className="secondary icon-square-btn"
                  title="Add new category"
                  onClick={() => setAddingCategory((v) => !v)}
                >
                  ＋
                </button>
              </div>
              {addingCategory && (
                <div className="inline-add-box">
                  <input
                    value={newCategoryName}
                    onChange={(e) => setNewCategoryName(e.target.value)}
                    placeholder="New category"
                    maxLength={80}
                  />
                  <button
                    type="button"
                    className="primary btn-compact"
                    disabled={pending || !newCategoryName.trim()}
                    onClick={() => {
                      startTransition(async () => {
                        const res = await createCategoryAction(newCategoryName.trim());
                        if (res.error) setError(res.error);
                        else if (res.category) {
                          const createdName = res.category.name;
                          setCategories((prev) => prev.includes(createdName) ? prev : [...prev, createdName].sort());
                          setCategory(createdName);
                          setNewCategoryName("");
                          setAddingCategory(false);
                        }
                      });
                    }}
                  >
                    Add
                  </button>
                </div>
              )}
            </div>
            <div>
              <label>Unit</label>
              <div className="inline-control-row">
                <select value={unitName} onChange={(e) => setUnitName(e.target.value)}>
                  {!units.some((u) => u.name === unitName) && (
                    <option value={unitName}>{unitName}</option>
                  )}
                  {units.map((u) => (
                    <option key={u.id} value={u.name}>{u.name}</option>
                  ))}
                </select>
                <button
                  type="button"
                  className="secondary icon-square-btn"
                  title="Add custom unit"
                  onClick={() => setAddingUnit((v) => !v)}
                >
                  ＋
                </button>
              </div>
              {addingUnit && (
                <div className="inline-add-box">
                  <input
                    value={newUnitName}
                    onChange={(e) => setNewUnitName(e.target.value)}
                    placeholder="New unit"
                    maxLength={40}
                  />
                  <button
                    type="button"
                    className="primary btn-compact"
                    disabled={pending || !newUnitName.trim()}
                    onClick={() => {
                      startTransition(async () => {
                        const res = await createUnitAction(newUnitName.trim());
                        if (res.error) setError(res.error);
                        else if (res.unit) {
                          setUnits((prev) => [...prev, res.unit!].sort((a, b) => a.name.localeCompare(b.name)));
                          setUnitName(res.unit.name);
                          setNewUnitName("");
                          setAddingUnit(false);
                        }
                      });
                    }}
                  >
                    Add
                  </button>
                </div>
              )}
            </div>
            <label>
              Pack size (pcs) *
              <input type="number" min={1} value={packSize} onChange={(e) => setPackSize(e.target.value)} />
            </label>
            <label>
              Warehouse stock (pcs) *
              <input type="number" min={0} value={available} onChange={(e) => setAvailable(e.target.value)} />
            </label>
            <label>
              Selling price (LKR)
              <input value={price} onChange={(e) => setPrice(e.target.value)} placeholder="e.g. 10.00" />
            </label>
          </div>
          <div className="form-controls">
            <button type="button" className="secondary btn-compact" onClick={() => setEditing(false)}>Cancel</button>
            <button
              type="button"
              className="primary btn-compact"
              disabled={pending || !name.trim()}
              onClick={() => {
                setError("");
                startTransition(async () => {
                  const res = await updateProductAction(product.sku, {
                    name: name.trim(),
                    category: category.trim(),
                    unitName,
                    packSize: Math.max(1, Math.trunc(Number(packSize) || 1)),
                    available: Math.max(0, Math.trunc(Number(available) || 0)),
                    price,
                  });
                  if (res.error) setError(res.error);
                  else setEditing(false);
                });
              }}
            >
              {pending ? "Saving…" : "Save changes"}
            </button>
          </div>
        </div>
      )}

      {error && <span className="stock-line-error">{error}</span>}
    </div>
  );
}
