-- Fotos públicas de perfil de jugadores. La app usa Firebase Auth, por lo que
-- las cargas a Storage se realizan con el rol anon de la llave pública.
BEGIN;

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
  'jugadores-fotos',
  'jugadores-fotos',
  true,
  5242880,
  ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE
SET public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Permitir subir fotos de jugadores" ON storage.objects;
CREATE POLICY "Permitir subir fotos de jugadores"
ON storage.objects
FOR INSERT
TO anon
WITH CHECK (bucket_id = 'jugadores-fotos');

COMMIT;
