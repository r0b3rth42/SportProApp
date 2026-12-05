BEGIN;

CREATE TABLE IF NOT EXISTS public.solicitudes_entrenador (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  entrenador_id varchar(128) NOT NULL REFERENCES public.usuarios(id) ON DELETE CASCADE,
  equipo_id uuid NOT NULL REFERENCES public.equipos(id) ON DELETE CASCADE,
  licencia_numero varchar(50) NOT NULL,
  estado varchar(20) NOT NULL DEFAULT 'PENDIENTE',
  decidido_por varchar(128) REFERENCES public.usuarios(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  decidido_en timestamptz,
  CONSTRAINT solicitudes_entrenador_estado_check
    CHECK (estado IN ('PENDIENTE', 'APROBADA', 'RECHAZADA'))
);

CREATE UNIQUE INDEX IF NOT EXISTS solicitudes_entrenador_pendiente_idx
  ON public.solicitudes_entrenador (entrenador_id)
  WHERE estado = 'PENDIENTE';

CREATE INDEX IF NOT EXISTS solicitudes_entrenador_equipo_estado_idx
  ON public.solicitudes_entrenador (equipo_id, estado);

ALTER TABLE public.solicitudes_entrenador DISABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION public.validar_solicitud_entrenador()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  academia_entrenador uuid;
  academia_equipo uuid;
BEGIN
  IF TG_OP = 'INSERT' THEN
    SELECT u.academia_id INTO academia_entrenador
    FROM public.usuarios u
    WHERE u.id = NEW.entrenador_id;

    SELECT e.academia_id INTO academia_equipo
    FROM public.equipos e
    WHERE e.id = NEW.equipo_id
      AND upper(e.status) = 'ACTIVE';

    IF academia_entrenador IS NULL OR academia_entrenador IS DISTINCT FROM academia_equipo THEN
      RAISE EXCEPTION 'El equipo debe estar activo y pertenecer a la academia del entrenador';
    END IF;

    IF NOT EXISTS (
      SELECT 1 FROM public.administradores a
      WHERE a.academia_id = academia_equipo
    ) THEN
      RAISE EXCEPTION 'La academia del equipo no tiene administradores registrados';
    END IF;

    RETURN NEW;
  END IF;

  IF NEW.entrenador_id IS DISTINCT FROM OLD.entrenador_id
     OR NEW.equipo_id IS DISTINCT FROM OLD.equipo_id
     OR NEW.licencia_numero IS DISTINCT FROM OLD.licencia_numero THEN
    RAISE EXCEPTION 'No se pueden cambiar los datos de una solicitud';
  END IF;

  IF OLD.estado <> 'PENDIENTE'
     OR NEW.estado NOT IN ('APROBADA', 'RECHAZADA')
     OR NEW.estado = OLD.estado THEN
    RAISE EXCEPTION 'La solicitud ya fue resuelta';
  END IF;

  IF NOT EXISTS (
    SELECT 1
    FROM public.administradores a
    JOIN public.equipos e ON e.academia_id = a.academia_id
    WHERE a.id = NEW.decidido_por
      AND e.id = OLD.equipo_id
  ) THEN
    RAISE EXCEPTION 'Solo un administrador de la academia del equipo puede resolver esta solicitud';
  END IF;

  NEW.decidido_en := now();
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS solicitudes_entrenador_validar ON public.solicitudes_entrenador;
CREATE TRIGGER solicitudes_entrenador_validar
BEFORE INSERT OR UPDATE ON public.solicitudes_entrenador
FOR EACH ROW
EXECUTE FUNCTION public.validar_solicitud_entrenador();

CREATE OR REPLACE FUNCTION public.notificar_solicitud_entrenador()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  nombre_equipo text;
  nombre_entrenador text;
BEGIN
  IF TG_OP = 'INSERT' THEN
    SELECT e.nombre INTO nombre_equipo
    FROM public.equipos e
    WHERE e.id = NEW.equipo_id;

    SELECT u.name INTO nombre_entrenador
    FROM public.usuarios u
    WHERE u.id = NEW.entrenador_id;

    INSERT INTO public.notificaciones (usuario_id, tipo, titulo, mensaje, referencia_id)
    SELECT a.id,
           'SOLICITUD_ENTRENADOR',
           'Solicitud para unirse a un equipo',
           format('%s solicita unirse a %s. Licencia: %s.', COALESCE(nombre_entrenador, 'Un entrenador'), COALESCE(nombre_equipo, 'el equipo'), NEW.licencia_numero),
           NEW.id::text
    FROM public.administradores a
    JOIN public.equipos e ON e.academia_id = a.academia_id
    WHERE e.id = NEW.equipo_id;

    RETURN NEW;
  END IF;

  IF OLD.estado = 'PENDIENTE' AND NEW.estado IN ('APROBADA', 'RECHAZADA') THEN
    IF NEW.estado = 'APROBADA' THEN
      INSERT INTO public.entrenadores_dt (id, equipo_id, licencia_numero)
      VALUES (NEW.entrenador_id, NEW.equipo_id, NEW.licencia_numero)
      ON CONFLICT (id) DO UPDATE
      SET equipo_id = EXCLUDED.equipo_id,
          licencia_numero = EXCLUDED.licencia_numero;
    END IF;

    SELECT e.nombre INTO nombre_equipo
    FROM public.equipos e
    WHERE e.id = NEW.equipo_id;

    INSERT INTO public.notificaciones (usuario_id, tipo, titulo, mensaje, referencia_id)
    VALUES (
      NEW.entrenador_id,
      'RESPUESTA_SOLICITUD_ENTRENADOR',
      CASE WHEN NEW.estado = 'APROBADA' THEN 'Solicitud aprobada' ELSE 'Solicitud no aprobada' END,
      CASE
        WHEN NEW.estado = 'APROBADA' THEN format('Tu solicitud para unirte a %s fue aprobada.', COALESCE(nombre_equipo, 'el equipo'))
        ELSE format('Tu solicitud para unirte a %s fue rechazada.', COALESCE(nombre_equipo, 'el equipo'))
      END,
      NEW.id::text
    );
  END IF;

  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS solicitudes_entrenador_notificaciones ON public.solicitudes_entrenador;
CREATE TRIGGER solicitudes_entrenador_notificaciones
AFTER INSERT OR UPDATE OF estado ON public.solicitudes_entrenador
FOR EACH ROW
EXECUTE FUNCTION public.notificar_solicitud_entrenador();

COMMIT;
