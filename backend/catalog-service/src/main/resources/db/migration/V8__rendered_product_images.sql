-- Product pictures rendered from the same 3D models used by the virtual try-on. The earlier photographs stay on disk.
UPDATE products
SET image_url = regexp_replace(image_url, '^/images/products/([a-z0-9-]+)\.webp$', '/images/products/3d/\1-hero.webp'),
    gallery_urls = '["' || regexp_replace(image_url, '^/images/products/([a-z0-9-]+)\.webp$', '/images/products/3d/\1-detail.webp')
        || '","' || regexp_replace(image_url, '^/images/products/([a-z0-9-]+)\.webp$', '/images/products/3d/\1-side.webp') || '"]'
WHERE id::text LIKE 'a1b2c3d4-00__-4000-8000-%'
  AND image_url ~ '^/images/products/[a-z0-9-]+\.webp$';
