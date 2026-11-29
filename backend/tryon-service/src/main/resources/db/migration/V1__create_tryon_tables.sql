-- 3D design of each watch, drawn by the browser. product_id is a catalogue product (another database: no foreign key).
CREATE TABLE watch_designs (
    product_id UUID PRIMARY KEY,
    traits TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- Try-on pictures a customer chose to keep. Product name and brand are a snapshot taken when the picture was saved.
CREATE TABLE tryon_photos (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    product_id UUID NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    brand_name VARCHAR(255),
    width INTEGER NOT NULL,
    height INTEGER NOT NULL,
    size_bytes INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_tryon_photos_owner ON tryon_photos(owner_id, created_at DESC);

-- The JPEG lives in its own table so that listing photos never reads image bytes.
CREATE TABLE tryon_photo_images (
    photo_id UUID PRIMARY KEY REFERENCES tryon_photos(id) ON DELETE CASCADE,
    data BYTEA NOT NULL
);
