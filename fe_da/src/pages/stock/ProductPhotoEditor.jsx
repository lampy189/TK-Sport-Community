import { useEffect, useRef, useState } from "react";
import ProductPhoto from "../../components/ui/ProductPhoto";
import { stockClient } from "./stockClient";

const formats = ["image/jpeg", "image/png", "image/webp"];
const maxBytes = 2 * 1024 * 1024;

export function ProductPhotoPicker({ product, revision, file, onSelect, disabled, children }) {
  const [preview, setPreview] = useState(null);
  const [error, setError] = useState("");
  const input = useRef(null);
  useEffect(() => {
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => setPreview({ file, url: reader.result });
    reader.readAsDataURL(file);
    return () => {
      reader.onload = null;
      if (reader.readyState === FileReader.LOADING) reader.abort();
    };
  }, [file]);

  function select(event) {
    const next = event.target.files[0];
    event.target.value = "";
    if (!next) return;
    setError("");
    if (!formats.includes(next.type) || next.size > maxBytes || next.size === 0) {
      setError("Chọn ảnh JPG, PNG hoặc WebP tối đa 2 MB.");
      return;
    }
    onSelect(next);
  }

  return <section className="stock-photo-editor" aria-label="Ảnh mặt hàng">
    <ProductPhoto sku={product?.sku} productId={product?.id} previewUrl={preview?.file === file ? preview.url : null} revision={revision} />
    <div className="stock-photo-controls">
      <strong>Ảnh mặt hàng</strong>
      <input ref={input} type="file" aria-label="Chọn tệp ảnh mặt hàng" accept={formats.join(",")} hidden disabled={disabled} onChange={select} />
      <small>JPG, PNG hoặc WebP, tối đa 2 MB.</small>
      <div className="stock-photo-actions">
        <button type="button" className="button button-secondary" disabled={disabled} onClick={() => input.current.click()}>
          {product || file ? "Chọn ảnh khác" : "Thêm ảnh"}
        </button>
        {file && <button type="button" className="button button-secondary" disabled={disabled} onClick={() => { setError(""); onSelect(null); }}>Bỏ ảnh đã chọn</button>}
        {children}
      </div>
      {file && <small>{file.name}</small>}
      {error && <p className="stock-error" role="alert">{error}</p>}
    </div>
  </section>;
}

export default function ProductPhotoEditor({ product, revision, onChanged, initialFile = null, initialError = "" }) {
  const [selected, setSelected] = useState(initialFile);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(initialError);
  const [notice, setNotice] = useState("");

  async function save(restore = false) {
    setBusy(true);
    setNotice("");
    setError("");
    try {
      if (restore) await stockClient.restorePhoto(product.id);
      else await stockClient.savePhoto(product.id, selected);
      setSelected(null);
      onChanged(product.id);
      setNotice(restore ? "Đã khôi phục ảnh mặc định." : "Đã cập nhật ảnh mặt hàng.");
    } catch (error) {
      setError(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <ProductPhotoPicker product={product} revision={revision} file={selected} disabled={busy}
        onSelect={file => { setSelected(file); setError(""); setNotice(""); }}>
        <button type="button" className="button button-primary" disabled={busy || !selected} onClick={() => save()}>Lưu ảnh</button>
        <button type="button" className="button button-secondary" disabled={busy} onClick={() => save(true)}>Dùng ảnh mặc định</button>
      </ProductPhotoPicker>
      {error && <p className="stock-error" role="alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
    </>
  );
}
