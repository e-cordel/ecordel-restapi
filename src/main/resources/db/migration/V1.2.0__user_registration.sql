ALTER TABLE public.cordel_user
    ADD COLUMN name character varying(255);

UPDATE public.cordel_user
SET name = COALESCE(NULLIF(BTRIM(username), ''), 'Usuário')
WHERE name IS NULL;

ALTER TABLE public.cordel_user
    ALTER COLUMN name SET NOT NULL,
    ADD COLUMN email_verified boolean NOT NULL DEFAULT true;

ALTER TABLE public.cordel_user
    ADD CONSTRAINT cordel_user_pkey PRIMARY KEY (id);

ALTER TABLE public.cordel_tags
    ADD CONSTRAINT cordel_tags_pkey PRIMARY KEY (cordel_id, tags);

ALTER TABLE public.user_authority
    DROP CONSTRAINT unique_user_authority,
    ADD CONSTRAINT user_authority_pkey PRIMARY KEY (user_id, authority_id);

ALTER TABLE public.cordel_authority
    ALTER COLUMN authority SET NOT NULL,
    ADD CONSTRAINT cordel_authority_pkey PRIMARY KEY (id),
    ADD CONSTRAINT cordel_authority_authority_key UNIQUE (authority);

CREATE TABLE public.email_verification (
    id uuid PRIMARY KEY,
    user_id bigint NOT NULL UNIQUE REFERENCES public.cordel_user (id),
    token_hash character varying(64) NOT NULL UNIQUE,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone
);

INSERT INTO public.cordel_authority (authority)
SELECT 'USER'
WHERE NOT EXISTS (
    SELECT 1
    FROM public.cordel_authority
    WHERE authority = 'USER'
);
