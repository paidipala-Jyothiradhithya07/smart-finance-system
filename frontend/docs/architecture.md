# Architecture

## System overview

```mermaid
flowchart LR
    B["Browser<br/>React + Vite"] -->|"/api"| N["Nginx<br/>serves the build, proxies /api"]
    N --> S["Spring Boot API<br/>controller → service → repository"]
    S --> D[("MySQL 8")]
    FL["Flyway<br/>V1, V2 migrations"] --> D
```

## Database

```mermaid
erDiagram
    USERS ||--o{ CATEGORIES : "owns (null = system default)"
    USERS ||--o{ BANK_STATEMENTS : uploads
    USERS ||--o{ TRANSACTIONS : has
    USERS ||--o{ BUDGETS : sets
    CATEGORIES ||--o{ TRANSACTIONS : classifies
    CATEGORIES ||--o{ BUDGETS : limits
    BANK_STATEMENTS ||--o{ TRANSACTIONS : "imports (cascade = undo)"

    USERS {
        bigint id PK
        string name
        string email "unique"
        string password_hash
        string role
        string currency
    }
    CATEGORIES {
        bigint id PK
        bigint user_id FK "nullable"
        string name
        string type "INCOME, EXPENSE or BOTH"
    }
    BANK_STATEMENTS {
        bigint id PK
        bigint user_id FK
        string file_name
        string file_hash "unique per user"
        string status
        date period_start
        date period_end
    }
    TRANSACTIONS {
        bigint id PK
        bigint user_id FK
        bigint bank_statement_id FK "null for manual rows"
        bigint category_id FK
        date transaction_date
        decimal amount "always positive"
        string type "CREDIT or DEBIT"
        decimal balance_after "nullable"
        string source "MANUAL or BANK_STATEMENT"
        string dedup_hash "unique per user"
    }
    BUDGETS {
        bigint id PK
        bigint user_id FK
        bigint category_id FK
        int budget_year
        int budget_month
        decimal amount
    }
```

## Statement import flow

```mermaid
flowchart TD
    A["Upload CSV or Excel"] --> B["File checks<br/>type, size, content"]
    B --> C["Read rows<br/>detect delimiter and header"]
    C --> D["Decide date order once per file"]
    D --> E["Validate each row"]
    E -->|invalid| R["Report row, column, reason"]
    E -->|valid| F["Sort into true time order"]
    F --> G{"File hash already imported?"}
    G -->|yes| X["ALREADY_IMPORTED"]
    G -->|no| H["Fingerprint each row<br/>skip rows already stored"]
    H --> I["Check running balances (warnings only)"]
    I --> J["Categorize and detect payment method"]
    J --> K["Save the file in one database transaction"]
    K --> L["Import report"]
    R --> L
```
