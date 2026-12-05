import Link from "next/link";
import { apiRequest, readSessionToken, requireAdminSession } from "../api-client";
import { WorkspaceLayout } from "../workspace-layout";
import { ProductPriceForm } from "./price-form";
import { AddNewProductPanel, ProductRowActions, type CatalogProduct, type StockUnit } from "./product-row-actions";

type Catalog = {
  products: CatalogProduct[];
  page: number;
  total: number;
};

export default async function CatalogPage({ searchParams }: {
  searchParams: Promise<{ q?: string; page?: string; posted?: string; category?: string; location?: string; imported?: string }>;
}) {
  const [token, filters] = await Promise.all([readSessionToken(), searchParams]);
  const q = typeof filters.q === "string" ? filters.q.trim().slice(0, 100) : "";
  const requestedPage = typeof filters.page === "string" ? filters.page : "1";
  const values = {
    q, category: typeof filters.category === "string" ? filters.category.slice(0, 100) : "",
    location: typeof filters.location === "string" ? filters.location.slice(0, 100) : "",
  };
  const [, { products, page, total }, { locations, categories, units }] = await Promise.all([
    requireAdminSession(),
    apiRequest<Catalog>(`stock?${new URLSearchParams({ ...values, page: requestedPage })}`, { token }),
    apiRequest<{ locations: { id: string; name: string }[]; categories: string[]; units: StockUnit[] }>("stock/options", { token }),
  ]);
  const pageLink = (number: number) => `/catalog?${new URLSearchParams({ ...values, page: String(number) })}`;

  return (
    <WorkspaceLayout current="catalog">
      <div className="page-heading">
        <div><h1>Catalog &amp; stock</h1><p>Manage wholesale products, units, prices and stock held by the warehouse or sales officers.</p></div>
        <div className="catalog-links">
          <AddNewProductPanel units={units} categories={categories} />
          <Link className="button primary" href="/catalog/stock/add">＋ Add stock</Link>
        </div>
      </div>
      {filters.posted === "1" && <p className="form-message success" role="status">Stock posted.</p>}
      {typeof filters.imported === "string" && /^\d{1,5}$/.test(filters.imported) &&
        <p className="form-message success" role="status">{filters.imported} products imported.</p>}
      <form action="/catalog" className="search-form">
        <input type="search" name="q" maxLength={100} defaultValue={q} placeholder="Search product name, SKU or barcode" aria-label="Search product name, SKU or barcode" />
        <select name="location" aria-label="Stock location" defaultValue={values.location}>
          <option value="">All stock locations</option><option value="warehouse">Main Warehouse</option>
          {locations.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </select>
        <select name="category" aria-label="Category" defaultValue={values.category}>
          <option value="">All categories</option>{categories.map((category) => <option key={category}>{category}</option>)}
        </select>
        <button className="secondary" type="submit">Search</button>
        {(q || values.category || values.location) && <Link className="button secondary" href="/catalog">Clear</Link>}
        <Link className="button secondary catalog-import-link" href="/catalog/import">↑ Import CSV / Excel</Link>
      </form>
      <section className="card transfer-items officer-table">
        <h2>Products</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Product</th><th>SKU</th><th>Unit / pack</th><th>Main Warehouse</th><th>Field stock</th><th>Status</th><th>Selling price</th><th>Actions</th></tr></thead>
            <tbody>{products.map((product) => (
              <tr key={product.sku}>
                <th scope="row">{product.name}</th><td>{product.sku}</td><td>{product.unitName || "Carton"} / {product.packSize} pcs</td>
                <td>{product.available.toLocaleString("en-LK")} pcs</td><td>{BigInt(product.fieldStock).toLocaleString("en-LK")} pcs</td>
                <td><span className={`status-badge${product.available ? "" : " empty-stock"}`}>{product.available ? "In stock" : "Warehouse empty"}</span></td>
                <td><ProductPriceForm key={product.priceCents} sku={product.sku} priceCents={product.priceCents} /></td>
                <td><ProductRowActions product={product} units={units} categories={categories} /></td>
              </tr>
            ))}</tbody>
          </table>
        </div>
        {!products.length && <p className="empty">No products on this page.</p>}
        <div className="officer-table-footer">
          <span className="hint">{products.length ? `Showing ${(page - 1) * 25 + 1}–${(page - 1) * 25 + products.length} of ${total} products` : "No products to show"}</span>
          <div className="catalog-links">
            {page > 1 && <Link className="button secondary" href={pageLink(page - 1)}>Previous</Link>}
            {page * 25 < total && <Link className="button secondary" href={pageLink(page + 1)}>Next</Link>}
            <Link className="button secondary" href="/transfers">⇄ Stock transfers</Link>
          </div>
        </div>
      </section>
    </WorkspaceLayout>
  );
}
