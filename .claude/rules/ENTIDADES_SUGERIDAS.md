# Entidades Sugeridas

Este documento não substitui a modelagem final do banco. Ele serve como contrato conceitual para alinhar backend, frontend e a pessoa responsável pelo PostgreSQL.

## Identidade e acesso

### users

Campos prováveis:
- id;
- name;
- email;
- password_hash;
- email_verified_at;
- status;
- created_at;
- updated_at.

### roles

Campos prováveis:
- id;
- name.

Roles iniciais:
- `STUDENT`;
- `ADMIN`;
- `CONTENT_REVIEWER`;
- `TEACHER`.

### user_roles

Relacionamento entre usuários e roles.

## Monetização

### plans

Campos prováveis:
- id;
- code;
- name;
- price;
- billing_cycle;
- active;
- created_at;
- updated_at.

### subscriptions

Campos prováveis:
- id;
- user_id;
- plan_id;
- provider;
- provider_subscription_id;
- status;
- started_at;
- expires_at;
- cancelled_at;
- created_at;
- updated_at.

### payments

Campos prováveis:
- id;
- user_id;
- subscription_id;
- provider;
- provider_payment_id;
- amount;
- status;
- paid_at;
- created_at;
- updated_at.

### ad_events

Campos prováveis:
- id;
- user_id;
- placement;
- event_type;
- created_at.

## Provas e questões

### exam_types

Campos prováveis:
- id;
- code;
- name;
- scoring_strategy;
- active.

Exemplos:
- `ENEM`;
- `VESTIBULAR`;
- `CONCURSO`;
- `CUSTOM`.

### exams

Campos prováveis:
- id;
- exam_type_id;
- title;
- description;
- year;
- duration_minutes;
- status;
- created_at;
- updated_at.

### subjects

Campos prováveis:
- id;
- name;
- area;
- active.

### skills

Campos prováveis:
- id;
- code;
- name;
- description;
- subject_id.

### questions

Campos prováveis:
- id;
- exam_id;
- subject_id;
- skill_id;
- statement;
- explanation;
- difficulty;
- position;
- status;
- source;
- created_at;
- updated_at.

### question_options

Campos prováveis:
- id;
- question_id;
- label;
- text;
- correct;
- position.

### question_assets

Campos prováveis:
- id;
- question_id;
- asset_type;
- url;
- width;
- height;
- hash;
- storage_key;
- created_at.

## Tentativas e respostas

### exam_attempts

Campos prováveis:
- id;
- user_id;
- exam_id;
- status;
- started_at;
- finished_at;
- total_time_seconds;
- created_at;
- updated_at.

### answers

Campos prováveis:
- id;
- attempt_id;
- question_id;
- selected_option_id;
- correct;
- time_spent_seconds;
- answered_at.

### scores

Campos prováveis:
- id;
- attempt_id;
- strategy;
- correct_answers;
- total_questions;
- percentage;
- estimated_score_min;
- estimated_score_max;
- official_score;
- metadata_json;
- created_at.

## Progresso e gamificação

### user_progress

Campos prováveis:
- id;
- user_id;
- xp;
- level;
- streak_days;
- last_study_date;
- updated_at.

### achievements

Campos prováveis:
- id;
- code;
- name;
- description;
- xp_reward;
- active.

### user_achievements

Campos prováveis:
- id;
- user_id;
- achievement_id;
- unlocked_at.

## Uploads

### uploads

Campos prováveis:
- id;
- uploaded_by;
- exam_type_id;
- file_name;
- file_url;
- status;
- questions_detected;
- assets_detected;
- error_message;
- created_at;
- updated_at.

### upload_items

Campos prováveis:
- id;
- upload_id;
- question_id;
- status;
- raw_content;
- created_at;
- updated_at.

