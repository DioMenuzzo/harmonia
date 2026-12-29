-- =====================================================================
-- MIGRAÇÃO 2026-12-29: simplificação dos perfis de usuário
--
-- ANTES: 3 perfis (RH, FINANCEIRO, CIAU). Desde a migração de
--        2026-09-18_permissoes_modulo.sql o acesso a cada módulo já não
--        depende mais do perfil (é uma permissão por conta, editável na
--        tela Gerenciar Usuários) -- então RH e FINANCEIRO não significavam
--        mais nada de diferente um do outro, eram só 2 rótulos para a
--        mesma coisa ("não é administrador"). CIAU continuava sendo o
--        único perfil que realmente trava alguma coisa (o acesso à própria
--        tela de Gerenciar Usuários).
--
-- DEPOIS: 2 perfis (USUARIO, ADMINISTRADOR). RH e FINANCEIRO viram USUARIO;
--         CIAU vira ADMINISTRADOR (mesmo perfil, nome mais direto). Nenhuma
--         conta muda de permissão por causa desta migração -- é só uma
--         troca de rótulo.
--
-- Este script PODE SER EXECUTADO COMO ESTÁ (não é comentário) e é
-- idempotente: rodar de novo não altera nada (as contas já migradas na
-- primeira vez já estão com perfil USUARIO/ADMINISTRADOR, então as
-- condições WHERE abaixo não encontram mais nenhuma linha para mudar).
--
--   psql -U <usuario> -d sysgest_hospital -f 2026-12-29_simplificar_perfis.sql
-- =====================================================================

BEGIN;

-- 1) Remove o CHECK antigo (RH/FINANCEIRO/CIAU) antes de poder gravar os
--    valores novos -- procura pelo nome real da constraint em vez de supor
--    o nome padrão do Postgres, para não falhar silenciosamente caso o
--    banco tenha sido criado com um nome diferente.
DO $$
DECLARE
    v_constraint_name text;
BEGIN
    SELECT con.conname INTO v_constraint_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    WHERE rel.relname = 'usuarios' AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) ILIKE '%perfil%';
    IF v_constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE usuarios DROP CONSTRAINT %I', v_constraint_name);
    END IF;
END $$;

-- 2) Renomeia os valores já salvos (idempotente: numa segunda execução,
--    perfil já não é mais 'CIAU'/'RH'/'FINANCEIRO' em nenhuma linha, então
--    estes UPDATEs não afetam nada).
UPDATE usuarios SET perfil = 'ADMINISTRADOR' WHERE perfil = 'CIAU';
UPDATE usuarios SET perfil = 'USUARIO' WHERE perfil IN ('RH', 'FINANCEIRO');

-- 3) Novo CHECK, só com os 2 perfis -- DROP IF EXISTS + ADD de novo faz
--    isto também ser idempotente numa segunda execução.
ALTER TABLE usuarios DROP CONSTRAINT IF EXISTS usuarios_perfil_check;
ALTER TABLE usuarios ADD CONSTRAINT usuarios_perfil_check
    CHECK (perfil IN ('USUARIO', 'ADMINISTRADOR'));

COMMIT;

-- =====================================================================
-- CONFERÊNCIA (rode depois; não altera nada)
--
--      SELECT nome_usuario, perfil, ativo
--      FROM usuarios
--      ORDER BY nome_usuario;
--
-- Confira que ninguém ficou com perfil RH/FINANCEIRO/CIAU (deve retornar
-- zero linhas):
--
--      SELECT nome_usuario, perfil FROM usuarios
--      WHERE perfil NOT IN ('USUARIO', 'ADMINISTRADOR');
-- =====================================================================
