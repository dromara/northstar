# Northstar UI - AI Agent Guide

> This file contains essential information for AI coding agents working on the Northstar盈富量化平台 (Northstar Quantitative Trading Platform).

## Project Overview

**Northstar UI** is a quantitative trading platform frontend built with Vue 3 and TypeScript. It provides real-time market data visualization, trading gateway management, strategy module management, and backtesting capabilities for financial trading operations.

- **Project Name**: northstar-ui
- **Version**: 8.9.0
- **Platform Name**: Northstar盈富量化平台 (Northstar Quantitative Trading Platform)
- **Author**: Kevin Huang (12959229@qq.com)
- **Repository**: Git repository

## Technology Stack

### Core Framework

| Technology | Version | Purpose                                                                 |
| ---------- | ------- | ----------------------------------------------------------------------- |
| Vue        | ^3.4.27 | Frontend framework with Composition API (`<script setup>` syntax)       |
| TypeScript | ^5.4.5  | Type system (strict mode disabled via `strict: false` in tsconfig.json) |
| Vite       | ^5.2.12 | Build tool and dev server                                               |
| Vue Router | ^4.3.2  | Routing (Hash mode by default, configurable via `VITE_ROUTER_HISTORY`)  |
| Pinia      | ^2.1.7  | State management with store pattern `useXxxStoreHook()`                 |

### UI & Styling

| Technology                 | Version | Purpose                                                              |
| -------------------------- | ------- | -------------------------------------------------------------------- |
| Element Plus               | ^2.8.4  | Primary UI component library with custom theming                     |
| Tailwind CSS               | ^3.4.4  | Utility-first CSS framework (dark mode: "class", preflight disabled) |
| SCSS/Sass                  | ^1.77.4 | CSS preprocessor for complex styles                                  |
| Animate.css                | ^4.1.1  | Animation library                                                    |
| @pureadmin/table           | ^3.1.2  | Table component from PureAdmin ecosystem                             |
| @pureadmin/descriptions    | ^1.2.1  | Description list component                                           |
| @pureadmin/theme           | ^3.2.0  | Theme preprocessor plugin for dynamic theming                        |
| vue-tippy                  | ^6.4.1  | Tooltip component                                                    |
| @imengyu/vue3-context-menu | ^1.4.2  | Right-click context menus                                            |

### Charts & Data Visualization

| Technology  | Version | Purpose                                                          |
| ----------- | ------- | ---------------------------------------------------------------- |
| ECharts     | ^5.5.0  | General charting library                                         |
| KLineCharts | ^9.8.12 | Financial candlestick charts with custom indicators and overlays |

### Code Editing

| Technology    | Version  | Purpose                                    |
| ------------- | -------- | ------------------------------------------ |
| monaco-editor | ^0.55.1  | Monaco Editor (VS Code editor) integration |
| highlight.js  | ^11.11.1 | Syntax highlighting                        |

### HTTP & Communication

| Technology           | Version | Purpose                                                   |
| -------------------- | ------- | --------------------------------------------------------- |
| Axios                | ^1.7.2  | HTTP client with custom interceptors via `PureHttp` class |
| sse.js               | ^2.6.0  | Server-Sent Events support for real-time data streaming   |
| @protobuf-ts/runtime | ^2.9.4  | Protocol Buffers runtime                                  |
| @protobuf-ts/plugin  | ^2.9.4  | Protocol Buffers plugin for code generation               |

### Utilities

| Technology  | Version  | Purpose                                   |
| ----------- | -------- | ----------------------------------------- |
| VueUse      | ^10.10.0 | Vue composition utilities                 |
| Dayjs       | ^1.11.11 | Date manipulation                         |
| js-cookie   | ^3.0.5   | Cookie handling for authentication        |
| mitt        | ^3.0.1   | Event emitter for component communication |
| qs          | ^6.12.1  | Query string parsing                      |
| pinyin-pro  | ^3.21.1  | Chinese pinyin conversion for menu search |
| sortablejs  | ^1.15.2  | Drag and drop functionality               |
| localforage | ^1.10.0  | IndexedDB wrapper for local storage       |

### Internationalization

| Technology | Version | Purpose                                                                      |
| ---------- | ------- | ---------------------------------------------------------------------------- |
| Vue I18n   | ^9.13.1 | i18n support with translations in `locales/zh-CN.yaml` and `locales/en.yaml` |

## Project Structure

```
├── build/                  # Vite build configuration
│   ├── cdn.ts             # CDN configuration for production
│   ├── compress.ts        # Compression plugin config (gzip/brotli)
│   ├── info.ts            # Build info plugin
│   ├── optimize.ts        # Dependency pre-bundling optimization
│   ├── plugins.ts         # Vite plugins setup
│   └── utils.ts           # Build utilities (alias, env wrapper, __APP_INFO__)
├── src/
│   ├── api/               # API request functions (organized by feature)
│   │   ├── gateway.ts     # Gateway management APIs (CRUD, connect/disconnect)
│   │   ├── module.ts      # Strategy module APIs
│   │   ├── trade.ts       # Trading APIs (orders, positions)
│   │   ├── user.ts        # User authentication APIs
│   │   ├── marketData.ts  # Market data APIs (ticks, bars)
│   │   ├── metadata.ts    # Metadata APIs (contracts, channels, strategies)
│   │   ├── playback.ts    # Playback APIs for historical data replay
│   │   ├── multichart.ts  # Multi-chart configuration APIs
│   │   ├── strategyExplorer.ts  # Strategy backtesting APIs
│   │   ├── notification.ts # Notification settings APIs
│   │   ├── logging.ts     # Log viewing APIs
│   │   └── routes.ts      # Dynamic route APIs
│   ├── assets/            # Static assets (icons, images, iconfonts)
│   ├── components/        # Reusable Vue components
│   │   ├── Chart/         # KLineCharts wrapper with extensions
│   │   │   ├── extension/ # Drawing tools (fibonacci, waves, lines, shapes)
│   │   │   ├── indicator/ # Technical indicators (MA, Chan, ZigZag, etc.)
│   │   │   ├── datafeed/  # RealTimeDataFeed, PlaybackDataFeed
│   │   │   └── i18n/      # Chart internationalization (zh-CN, en-US)
│   │   ├── ContractSelection/  # Contract selector with search
│   │   ├── ReAuth/        # Permission button component
│   │   ├── ReDialog/      # Dialog wrapper component
│   │   ├── ReIcon/        # Icon components (Iconify, FontIcon)
│   │   ├── ReCol/         # Responsive column component
│   │   ├── RePureTableBar/ # Table toolbar component
│   │   ├── ReSegmented/   # Segmented control component
│   │   └── ReText/        # Text overflow component
│   ├── config/            # Platform configuration loader
│   ├── directives/        # Custom Vue directives
│   │   ├── auth/          # Permission directive (v-auth)
│   │   ├── copy/          # Copy to clipboard (v-copy)
│   │   ├── longpress/     # Long press detection (v-longpress)
│   │   ├── optimize/      # Performance optimization (v-optimize)
│   │   └── ripple/        # Ripple effect (v-ripple)
│   ├── layout/            # Layout components and themes
│   │   ├── components/    # Layout sub-components (navbar, sidebar, tabs, etc.)
│   │   ├── hooks/         # Layout-related composables
│   │   └── theme/         # Theme configuration and color schemes
│   ├── lib/               # Third-party libraries
│   │   └── xyz/redtorch/pb/  # Protocol Buffer definitions
│   │       ├── core_enum.ts    # Enum definitions (Direction, OffsetFlag, etc.)
│   │       └── core_field.ts   # Field/message definitions
│   ├── plugins/           # Plugin configurations
│   │   ├── elementPlus.ts # Element Plus setup with theme
│   │   ├── i18n.ts        # Vue I18n setup
│   │   └── echarts.ts     # ECharts setup
│   ├── router/            # Vue Router configuration
│   │   ├── index.ts       # Main router with guards and auto-import
│   │   ├── modules/       # Route modules (auto-imported from *.ts)
│   │   │   ├── gateway.ts     # Gateway management routes
│   │   │   ├── trading.ts     # Trading center routes
│   │   │   ├── module.ts      # Module management routes (交易自动化 group)
│   │   │   ├── error.ts       # Error page routes
│   │   │   ├── home.ts        # Home/welcome routes
│   │   │   ├── log-viewer.ts  # Log viewer routes
│   │   │   └── remaining.ts   # Static routes (login, 404, etc.)
│   │   └── utils.ts       # Router utilities (flattening, sorting)
│   ├── store/             # Pinia stores
│   │   ├── modules/       # Store modules
│   │   │   ├── app.ts             # App state (sidebar, device)
│   │   │   ├── connectionStore.ts # WebSocket/connection management
│   │   │   ├── epTheme.ts         # Element Plus theme settings
│   │   │   ├── gateway.ts         # Gateway state
│   │   │   ├── marketData.ts      # Market data cache
│   │   │   ├── metadata.ts        # System metadata
│   │   │   ├── module.ts          # Strategy modules state
│   │   │   ├── multicharts.ts     # Multi-chart configurations
│   │   │   ├── multiTags.ts       # Tab state management
│   │   │   ├── permission.ts      # Route permissions
│   │   │   ├── playback.ts        # Playback state
│   │   │   ├── settings.ts        # User settings
│   │   │   ├── tradePanel.ts      # Trading panel state
│   │   │   └── user.ts            # User authentication state
│   │   ├── types.ts       # Store type definitions
│   │   └── utils.ts       # Store utilities
│   ├── style/             # Global styles (SCSS)
│   │   ├── contextmenu.scss   # Context menu styling
│   │   ├── dark.scss          # Dark theme variables
│   │   ├── element-plus.scss  # Element Plus overrides
│   │   ├── index.scss         # Main style entry
│   │   ├── reset.scss         # CSS reset
│   │   ├── sidebar.scss       # Sidebar styling
│   │   ├── tailwind.css       # Tailwind directives
│   │   └── transition.scss    # Transition animations
│   ├── utils/             # Utility functions
│   │   ├── http/          # HTTP client (PureHttp class)
│   │   ├── localforage/   # IndexedDB wrapper for local storage
│   │   ├── auth.ts        # Authentication utilities
│   │   ├── message.ts     # Element Plus message wrapper
│   │   ├── mitt.ts        # Event bus instance
│   │   ├── moduleChartIndicators.ts # Module chart indicator localStorage cache & restore: indicators are aggregated into groups with automatic main/sub pane assignment (shared by module runtime & trade details views)
│   │   └── ...            # Other utilities
│   ├── views/             # Page components (organized by feature)
│   │   ├── gateway/       # Gateway management pages
│   │   ├── module/        # Module management (desktop/mobile variants)
│   │   ├── multicharts/   # Multi-chart view
│   │   ├── strategy-explorer/  # Strategy backtesting
│   │   ├── priceboard/    # Price board with real-time ticks
│   │   ├── options-calendar/   # Options calendar
│   │   ├── log-viewer/    # Log viewer pages
│   │   ├── login/         # Login page
│   │   ├── mobile-chart/  # Mobile-optimized chart
│   │   ├── error/         # Error pages (403, 404, 500)
│   │   ├── permission/    # Permission management
│   │   ├── welcome/       # Welcome/dashboard page
│   │   └── reset/         # Reset password page
│   ├── App.vue            # Root component
│   └── main.ts            # Application entry point
├── types/                 # Global TypeScript declarations
│   ├── global.d.ts        # Global types and interfaces
│   ├── northstar.d.ts     # Domain-specific types (ModuleVO, GatewayVO, etc.)
│   ├── router.d.ts        # Route type definitions
│   ├── shims-tsx.d.ts     # TSX type declarations
│   └── shims-vue.d.ts     # Vue SFC type declarations
├── locales/               # i18n translation files
│   ├── zh-CN.yaml         # Chinese translations
│   └── en.yaml            # English translations
├── public/                # Static public assets
│   ├── platform-config.json  # Runtime platform configuration
│   └── ns.ico             # Favicon
├── tests/                 # Unit tests (Vitest)
│   └── unit/              # Unit test specs (*.spec.ts)
├── build/                 # Build configuration
├── Dockerfile             # Docker build configuration
├── package.json           # Project dependencies
├── pnpm-lock.yaml         # Lock file for pnpm
├── tsconfig.json          # TypeScript configuration
├── vite.config.ts         # Vite configuration
├── tailwind.config.ts     # Tailwind CSS configuration
├── eslint.config.js       # ESLint flat config
├── stylelint.config.js    # Stylelint configuration
├── commitlint.config.js   # Commit lint configuration
├── .prettierrc.js         # Prettier configuration
├── .lintstagedrc          # Lint-staged configuration
├── postcss.config.js      # PostCSS configuration
├── vitest.config.ts       # Vitest unit test configuration
```

## Build and Development Commands

### Prerequisites

- **Node.js**: ^18.18.0 || ^20.9.0 || >=21.1.0
- **pnpm**: >=9 (enforced via `preinstall` script)

### Development

```bash
# Start development server (port 8848 by default, configurable via VITE_PORT)
pnpm dev
# or
pnpm serve

# Type checking
pnpm typecheck

# Preview production build
pnpm preview

# Build and preview
pnpm preview:build
```

### Production Build

```bash
# Production build (ES2020 target, outputs to dist/)
pnpm build

# Staging build
pnpm build:staging

# Build with bundle analyzer report (opens report.html)
pnpm report
```

### Code Quality

```bash
# Run all linters (ESLint + Prettier + Stylelint)
pnpm lint

# Individual linters
pnpm lint:eslint      # ESLint for JS/TS/Vue files
pnpm lint:prettier    # Prettier formatting
pnpm lint:stylelint   # Stylelint for CSS/SCSS/Vue files
```

### Maintenance

```bash
# Clean cache and reinstall dependencies
pnpm clean:cache

# Optimize SVG files
pnpm svgo

# Update Protocol Buffer definitions from .proto files
pnpm update-proto     # Updates both enum and field definitions
pnpm update-enum      # Update enum definitions only
pnpm update-field     # Update field definitions only
```

## Code Style Guidelines

### ESLint Configuration

Located in `eslint.config.js`, uses flat config format:

- **Plugins**: Vue, TypeScript, Prettier
- **Rules**: Vue 3 essential + recommended, TypeScript strict
- **Key rules**:
  - `@typescript-eslint/no-explicit-any`: off (explicitly allowed)
  - `@typescript-eslint/consistent-type-imports`: error with inline fix
  - `@typescript-eslint/no-unused-vars`: error (args/vars with `_` prefix ignored)
  - Vue self-closing tags required (void, normal, component, svg, math)
  - `no-unused-vars`: error

### Prettier Configuration

Located in `.prettierrc.js`:

| Option                     | Value                     |
| -------------------------- | ------------------------- |
| Print width                | 100                       |
| Tab width                  | 2                         |
| Single quotes              | false (use double quotes) |
| Trailing commas            | none                      |
| Arrow function parentheses | avoid                     |
| Bracket spacing            | true                      |

### Stylelint Configuration

Located in `stylelint.config.js`:

- Extends: standard, html/vue, recess-order
- SCSS support with custom syntax (postcss-scss)
- Tailwind directives allowed: `tailwind`, `apply`, `variants`, `responsive`, `screen`
- Vue deep selectors supported: `:deep`, `::v-deep`, `v-deep`
- SCSS at-rules ignored: `function`, `if`, `each`, `include`, `mixin`, `use`
- Property order enforced via `order/order` rule

### Commit Convention

Uses Conventional Commits with commitlint (`commitlint.config.js`). Allowed types:

| Type       | Description              |
| ---------- | ------------------------ |
| `feat`     | New features             |
| `fix`      | Bug fixes                |
| `perf`     | Performance improvements |
| `style`    | Code style changes       |
| `docs`     | Documentation            |
| `test`     | Tests                    |
| `refactor` | Code refactoring         |
| `build`    | Build system             |
| `ci`       | CI/CD changes            |
| `chore`    | Maintenance              |
| `revert`   | Revert changes           |
| `wip`      | Work in progress         |
| `workflow` | Workflow changes         |
| `types`    | Type definitions         |
| `release`  | Releases                 |

Rules:

- Body must have leading blank line
- Footer should have leading blank line
- Header max length: 108 characters
- Subject and type cannot be empty

### Lint-Staged

The `.lintstagedrc` configuration covers:

- JS/TS files: Prettier + ESLint
- Vue files: Prettier + ESLint + Stylelint
- CSS/SCSS/HTML: Prettier + Stylelint
- JSON/Markdown: Prettier

## Testing Instructions

### Unit Testing with Vitest

```bash
# Run unit tests (Vitest, config in vitest.config.ts)
pnpm test
```

- Test files are located in `tests/unit/` (e.g. `multicharts.spec.ts` for linked chart source logic, `kline-utils.spec.ts` for K-line data merging, `rlChartOptions.spec.ts` / `rlApi.spec.ts` for the RL training pages and API contract)
- Note: klinecharts is aliased to its ESM dist in `vitest.config.ts` because its CJS entry does not provide named exports like `ActionType` in a Node environment

### E2E Testing with Playwright

浏览器端 E2E 独立放在同级 `northstar-e2e/`，在该目录执行：

```bash
pnpm test           # 全部浏览器项目
pnpm test:chrome    # Chromium
pnpm test:firefox   # Firefox
pnpm test:edge      # Edge
pnpm test:ui        # Playwright UI
pnpm typecheck
```

运行前需要可访问的被测前端、后端及浏览器；默认地址为 `https://localhost`，可通过 `E2E_BASE_URL` 覆盖。

`support/northstar.ts` 提供 `app` 与 worker 级 `workerApp` fixture，`NorthstarApp` 封装登录、网关、模组、交易和图表操作。用例位于 `tests/*.spec.ts`，默认单 worker 串行执行。

### Test Files

| File                                                       | Description                                                                                                                                                                                                                                                                                    |
| ---------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `../northstar-e2e/tests/00-user.spec.ts`                   | User login/logout tests                                                                                                                                                                                                                                                                        |
| `../northstar-e2e/tests/01-gateway.spec.ts`                | Gateway CRUD, connect/disconnect, money operations                                                                                                                                                                                                                                             |
| `../northstar-e2e/tests/02-i18n.spec.ts`                   | Language switching, i18n verification                                                                                                                                                                                                                                                          |
| `../northstar-e2e/tests/03-logging.spec.ts`                | Log viewing, filtering                                                                                                                                                                                                                                                                         |
| `../northstar-e2e/tests/04-priceboard.spec.ts`             | Price board display, real-time updates                                                                                                                                                                                                                                                         |
| `../northstar-e2e/tests/05-multicharts.spec.ts`            | Multi-chart layout, configuration                                                                                                                                                                                                                                                              |
| `../northstar-e2e/tests/06-chart.spec.ts`                  | Chart rendering, indicators, overlays                                                                                                                                                                                                                                                          |
| `../northstar-e2e/tests/07-trading.spec.ts`                | Order placement, position management, account performance details and statistics                                                                                                                                                                                                               |
| `../northstar-e2e/tests/08-module.spec.ts`                 | Module creation, configuration, lifecycle                                                                                                                                                                                                                                                      |
| `../northstar-e2e/tests/09-moduleRt.spec.ts`               | Module runtime operations, adjustments                                                                                                                                                                                                                                                         |
| `../northstar-e2e/tests/11-contractConfig.spec.ts`         | Contract leverage/commission configuration                                                                                                                                                                                                                                                     |
| `../northstar-e2e/tests/12-strategyExplorer.spec.ts`       | Strategy explorer backtest tasks                                                                                                                                                                                                                                                               |
| `../northstar-e2e/tests/13-playback.spec.ts`               | PLAYBACK gateway preload, playback-to-finish, bar-by-bar, reset                                                                                                                                                                                                                                |
| `../northstar-e2e/tests/14-rlTraining.spec.ts`             | RL training: task creation cascade, detail charts, adjust params                                                                                                                                                                                                                               |
| `../northstar-e2e/tests/15-rlAIAnalysis.spec.ts`           | RL AI analysis: workspace tabs, no-provider degradation, stubbed chat, feedback CRUD                                                                                                                                                                                                           |
| `../northstar-e2e/tests/16-smartManualTrade.spec.ts`       | Smart manual trading: review records/note drafting, AI summary draft & distill (stubbed SSE), AI strategy CRUD, AI entry analysis                                                                                                                                                              |
| `../northstar-e2e/tests/17-chartLoading.spec.ts`           | Chart loading mechanism: single request per chart load (no backward chain), linked scroll fast path (no refetch within loaded range), out-of-range linked fetch fires once, period switch issues one request; uses PLAYBACK fixed data with playback idle so chart-data requests are countable |
| `../northstar-e2e/tests/18-multichartInteractions.spec.ts` | Multi-chart context menus, indicators, drawing state, fullscreen toolbar, screenshot, linked scrolling and clicking                                                                                                                                                                            |

## Runtime Architecture

### Configuration System

Platform configuration is loaded dynamically from `public/platform-config.json` at runtime:

```json
{
  "Version": "8.0.0",
  "Title": "Northstar盈富量化平台",
  "FixedHeader": true,
  "HiddenSideBar": false,
  "MultiTagsCache": false,
  "KeepAlive": true,
  "Locale": "zh",
  "Layout": "horizontal",
  "Theme": "default",
  "DarkMode": true,
  "OverallStyle": "dark",
  "Grey": false,
  "Weak": false,
  "HideTabs": false,
  "HideFooter": true,
  "Stretch": false,
  "SidebarStatus": true,
  "EpThemeColor": "#F55600",
  "ShowLogo": false,
  "ShowModel": "smart",
  "MenuArrowIconNoTransition": false,
  "CachingAsyncRoutes": true,
  "TooltipEffect": "light",
  "ResponsiveStorageNameSpace": "responsive-",
  "MenuSearchHistory": 6
}
```

Configuration is loaded via `getPlatformConfig()` in `src/config/index.ts` and applied to the Vue app instance.

### State Management (Pinia)

Key store modules in `src/store/modules/`:

| Store                | Purpose                                                |
| -------------------- | ------------------------------------------------------ |
| `user.ts`            | Authentication, user data, login/logout                |
| `permission.ts`      | Route permissions, menu generation                     |
| `app.ts`             | Application state (sidebar collapse, device detection) |
| `gateway.ts`         | Trading gateway management state                       |
| `marketData.ts`      | Real-time market data cache (ticks, bars)              |
| `module.ts`          | Strategy module state and operations                   |
| `multicharts.ts`     | Multi-chart configurations                             |
| `playback.ts`        | Market data playback state                             |
| `tradePanel.ts`      | Trading panel visibility and state                     |
| `metadata.ts`        | System metadata (contracts, channels, strategies)      |
| `connectionStore.ts` | WebSocket/connection management                        |
| `multiTags.ts`       | Multi-tab state management                             |
| `epTheme.ts`         | Element Plus theme settings                            |
| `settings.ts`        | User application settings                              |

Access pattern: `useXxxStoreHook()` (e.g., `useUserStoreHook()`, `useGatewayStoreHook()`)

### HTTP Client Architecture

Custom `PureHttp` class in `src/utils/http/index.ts`:

- **Base URL**: `/northstar` (proxied to backend in development)
- **Timeout**: 0 (no timeout by default)
- **Request Interceptors**:
  - Inject `CSRF_token` header from cookies for authentication
  - Inject `Accept-Language` header based on current locale
- **Response Interceptors**:
  - 403 responses redirect to login page
  - Error messages displayed via Element Plus message component
- **Usage**: `http.request<T>(method, url, config)`, `http.get<T>(url)`, `http.post<T>(url, data)`

### Router Architecture

Located in `src/router/`:

- **Static routes**: Auto-imported from `src/router/modules/*.ts` (excluding `remaining.ts`)
  ```typescript
  const modules = import.meta.glob(["./modules/**/*.ts", "!./modules/**/remaining.ts"], {
    eager: true
  });
  ```
- **Dynamic routes**: Handled via `initRouter()` for async route loading after authentication
- **Route flattening**: Routes with depth > 2 are flattened to 2 levels via `formatTwoStageRoutes()`
- **History modes**: Hash (default) or HTML5 history via `VITE_ROUTER_HISTORY` env var
- **Authentication**: Route guards check for cookies, redirect to `/login` if missing
- **Route utilities**: `src/router/utils.ts` provides sorting, flattening, and hierarchy building

### Session Management

- Session validated every 15 minutes of mouse activity
- Validation endpoint: `/user/validate`
- Automatic redirect to login on session expiration
- Token stored in cookies via `js-cookie` (key: `authorized-token`)
- Logout clears cookies, resets router, redirects to login

### Protocol Buffer Integration

Protocol Buffer definitions in `src/lib/xyz/redtorch/pb/`:

- `core_enum.ts` - Enum definitions (DirectionEnum, OffsetFlagEnum, etc.)
- `core_field.ts` - Message/field definitions (BarField, TickField, etc.)

Update commands (requires `protoc` compiler):

```bash
pnpm update-proto     # Updates both files
pnpm update-enum      # Update enum definitions only
pnpm update-field     # Update field definitions only
```

Proto source files: `src/lib/xyz/redtorch/pb/core_enum.proto`, `core_field.proto`

### Chart Architecture

The Chart component (`src/components/Chart/`) wraps KLineCharts:

- **Data Feeds**: `RealTimeDataFeed.ts`, `PlaybackDataFeed.ts`
- **Extensions**: Drawing tools in `extension/` (fibonacci, waves, lines, shapes)
- **Indicators**: All chart indicators are computed on the backend (shared `IndicatorSeriesCalculator`, same calibration as trade review) and fetched together with K-line bars via `/marketdata/chart/{contractId}/{interval}` (realtime) or `/playback/chart/{contractId}/{interval}` (playback). The frontend only renders server values as passthrough: indicator values are merged into K-line rows (field name = line name) and mounted via identity-`calc` templates (`src/utils/serverIndicators.ts`, template factory `src/utils/indicatorTemplate.ts`). Indicator type metadata (option lists, default params, multi-valued vs single-valued, multi-period support) is defined ONCE on the backend (`IndicatorTypeRegistry`) and fetched from `/metadata/indicator-types` into the `indicatorTypes` store (loaded in `main.ts`, retried before chart data loads); single-value indicators with exactly one parameter support multi-period expansion by rule. Indicator specs (name + params) are built by `src/utils/indicatorSpecs.ts` from that registry + `indicatorPreference_<name>` localStorage cache; params are edited per indicator in the chart preference dialog (same interaction as trade review preference) and open charts refresh via the `multicharts` store `preferenceVersion` watch. Indicator line styles (color/width) are adjusted via the tooltip settings icon everywhere indicators render (multicharts, trade review, module runtime, backtest trade details): clicking ANY indicator's settings icon opens ONE dialog listing ALL indicator lines of that chart (color picker + inline width slider per line, bar-type indicators excluded as they follow candle colors). The shared dialog lives in `src/utils/indicatorStyleDialog.ts` (+ pure cache/icon helpers in `src/utils/indicatorStyleSettings.ts`, localStorage key `indicatorStyle_<lineName>`), is applied at mount time by `serverIndicators.ts` / `moduleChartIndicators.ts`, and is honored by the passthrough template (`indicatorTemplate.ts`, whose default color is a deterministic hash of the line name). There is NO frontend indicator calculation and NO frontend custom indicator feature.
- **Internationalization**: Chart UI labels in `i18n/` (zh-CN, en-US)
- **Actions**: Trading actions overlay (`tradingActions.ts`)
- **Utils**: K-line utilities (`kline-utils.ts`)

## Deployment

### Docker Build

Multi-stage Dockerfile provided:

```dockerfile
# Build stage
FROM node:18-alpine as build-stage
WORKDIR /app
RUN corepack enable && corepack prepare pnpm@8.6.10 --activate
RUN npm config set registry https://registry.npmmirror.com
COPY .npmrc package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile
COPY . .
RUN pnpm build

# Production stage
FROM nginx:stable-alpine as production-stage
COPY --from=build-stage /app/dist /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
```

Build and run:

```bash
docker build -t northstar-monitor .
docker run -p 80:80 northstar-monitor
```

### Environment Variables

| Variable              | Description                       | Default | File              |
| --------------------- | --------------------------------- | ------- | ----------------- |
| `VITE_PORT`           | Dev server port                   | 8848    | `.env`            |
| `VITE_HIDE_HOME`      | Hide home page                    | `false` | `.env`            |
| `VITE_PUBLIC_PATH`    | Base URL path                     | `/`     | `.env.production` |
| `VITE_ROUTER_HISTORY` | Router history mode (`hash`/`h5`) | `hash`  | `.env.production` |
| `VITE_CDN`            | Use CDN for dependencies          | `false` | `.env.production` |
| `VITE_COMPRESSION`    | Build compression type            | `none`  | `.env.production` |

Compression options: `gzip`, `brotli`, `both`, `gzip-clear`, `brotli-clear`, `both-clear`, `none`

### Build Targets

- **Target**: ES2020 for modern browser support
- **Output directory**: `dist/`
- **Asset structure**:
  - JS: `static/js/[name]-[hash].js`
  - CSS: `static/css/[name]-[hash].css`
  - Assets: `static/[ext]/[name]-[hash].[ext]`
- **Chunk size warning limit**: 4000kb
- **Source maps**: Disabled in production

## Security Considerations

1. **Authentication**: Token-based authentication with CSRF protection via `CSRF_token` HTTP header
2. **Session timeout**: Idle detection with automatic validation every 15 minutes
3. **Route guards**: Authentication required for protected routes, redirects to `/login`
4. **Context menu**: Default browser context menu disabled via `window.addEventListener("contextmenu", e => e.preventDefault())` in main.ts
5. **Proxy configuration**: API requests proxied to `/northstar` endpoint to avoid CORS issues
6. **Input validation**: Form validation through Element Plus form rules
7. **HTTPS**: Production deployment should use HTTPS (configured in Docker/nginx)

## Key Conventions for AI Agents

1. **Vue Components**: Always use `<script setup>` syntax for new components
2. **TypeScript**: Strict mode is disabled; `any` type is allowed but use sparingly
3. **Imports**:
   - Use `@/` alias for src directory imports
   - Use `@build/` alias for build directory imports
   - Use type imports with `import type { ... }` for TypeScript types
4. **Styling**:
   - Prefer Tailwind utility classes for simple styles
   - Use SCSS for complex component styles
   - Use CSS variables from Element Plus theme (`var(--el-color-primary)`)
5. **Internationalization**:
   - All user-facing strings must use `$t()` in templates or `transformI18n()` in TS
   - Add keys to both `locales/zh-CN.yaml` and `locales/en.yaml`
6. **API Calls**: Use the `http` instance from `@/utils/http` for all API requests
7. **State Management**: Use Pinia stores with the `useXxxStoreHook()` pattern
8. **Route Definitions**: Add new routes to `src/router/modules/*.ts` for auto-import
9. **Icons**: Use `@iconify/vue` components (`IconifyIconOffline`, `IconifyIconOnline`) or FontIcon
10. **Protobuf**: Update proto definitions using `pnpm update-proto` when backend schema changes
11. **Chart Components**: Use the Chart component in `src/components/Chart/` for K-line charts
12. **Element IDs**: Playwright tests rely on element IDs (e.g., `#btnLogin`, `#optAccountId`); maintain these for test compatibility
13. **File Naming**: Use PascalCase for Vue components, camelCase for TS files, kebab-case for CSS
14. **Chart Indicators**: All indicator values come from the backend (see "Chart Architecture"); do not add KLineCharts `calc`-based indicator templates or frontend indicator computation

## Domain Terminology

Understanding these terms is crucial for working on this codebase:

| Term                          | Description                                                                                   |
| ----------------------------- | --------------------------------------------------------------------------------------------- |
| **Gateway (网关)**            | A component that connects to external trading interfaces                                      |
| **Market Gateway (行情网关)** | Receives real-time market data from exchanges                                                 |
| **Trade Gateway (交易网关)**  | Sends trading orders, corresponds to a trading account                                        |
| **Contract (合约)**           | A uniquely identifiable instrument (stock, forex, futures, option, crypto)                    |
| **Strategy (策略)**           | Trading algorithm defining automated trading logic                                            |
| **Module (模组)**             | An automated trading unit defining which strategy trades on which account for which contracts |
| **Module Account (模组账户)** | Internal logical ledger within a module, affects trading algorithm decisions                  |
| **K-Line/K线**                | Candlestick chart data representing price movements                                           |
| **Tick (行情)**               | Real-time market data snapshot                                                                |
| **Bar (K线数据)**             | Aggregated OHLCV data for a time period                                                       |
| **Position (持仓)**           | Current holding of a contract                                                                 |
| **Order (委托)**              | Trading order request                                                                         |
| **Trade (成交)**              | Executed order                                                                                |
| **Chan (缠论)**               | Chan Lun technical analysis method                                                            |
| **Playback (回放)**           | Historical data replay for testing                                                            |
| **Backtest (回测)**           | Strategy testing on historical data                                                           |

## Feature Modules

### Gateway Management (`src/views/gateway/`)

- Create/edit/delete market and trade gateways
- Connect/disconnect gateway connections
- View gateway status and subscribed contracts
- Money deposit/withdrawal for trade gateways
- Playback gateway control for historical data replay

### Trading Center (`src/views/` via `trading.ts` routes)

- **Price Board**: Real-time price tickers with change indicators
- **Multi-Charts**: Multiple synchronized K-line charts
- **Mobile Chart**: Mobile-optimized chart view
- **Options Calendar**: Options expiration calendar view

### Module Management (`src/views/module/`)

- **Module Mgmt**: Create, configure, and manage trading modules
- **Module Runtime**: Real-time module monitoring and control
- Desktop and mobile-responsive layouts

### Strategy Explorer (`src/views/strategy-explorer/`)

- Backtest strategy on historical data
- View backtest results and performance metrics
- Compare different strategy configurations

### RL Training (`src/views/rl/training/`)

- RL training task list (`index.vue`), creation dialog (`components/TaskCreateDialog.vue`) and detail page (`detail.vue`); `components/TrainingAnalysisData.vue` presents per-round health, contract/evaluation metrics, experiment lineage, robustness and suggestion feedback; AI reports and metric chat are separate flows in `AIAnalysisReportDialog.vue` and `AIAnalysisChatDialog.vue`
- Task lifecycle is three-stage: **create (CREATED) → load data (LOADING→READY, market data persisted to local CSV on the backend) → start training (RUNNING)**; the list page shows "加载数据" / "开始训练" actions by status and polls every 3s while RUNNING or LOADING
- Hyperparameter forms are rendered dynamically from the model's `hyperParamFields` (no hardcoded fields); chart option builders live in `chartOptions.ts` (pure functions, unit-tested in `tests/unit/rlChartOptions.spec.ts`)
- Backend APIs in `src/api/rl.ts` under `/rl/**` (see `tests/unit/rlApi.spec.ts` for the contract)
- RL contract selection reuses the standard `ContractSelection` with `channelType="PLAYBACK"` (same index-contract source as Strategy Explorer)

### Log Viewer (`src/views/log-viewer/`)

- View system logs and module logs
- Filter by log level and module
- Real-time log streaming

## Development Environment

### Vite Configuration

- **Dev Server**: Port 8848, host 0.0.0.0
- **Proxy**: `/northstar` -> `http://localhost`
- **HMR**: Pre-warmed files for faster startup
- **Plugins**: Vue, Vue JSX, Vue I18n, Inspector, Theme preprocessor, SVG loader, Monaco Editor

### TypeScript Configuration

- **Target**: ES2020
- **Module**: ES2020
- **Module Resolution**: Bundler
- **Strict**: false (allow any type)
- **Paths**: `@/*` -> `src/*`, `@build/*` -> `build/*`

### Path Aliases

| Alias     | Target   |
| --------- | -------- |
| `@/`      | `src/`   |
| `@build/` | `build/` |

## Troubleshooting

### Common Issues

0. **pnpm 10+ (e.g. 12.x) install/startup failures**: pnpm 10 moved settings out of `package.json`'s `pnpm` field and `.npmrc` into `pnpm-workspace.yaml` (camelCase keys). This project keeps `allowBuilds` (esbuild/vue-demi build-script approval), `shamefullyHoist`, `shellEmulator`, `strictPeerDependencies`, `allowedDeprecatedVersions` and `peerDependencyRules` in `pnpm-workspace.yaml`. `shamefullyHoist` is required: `vite-plugin-cdn-import` reads `<root>/node_modules/<pkg>/package.json` at config load (e.g. `vue-demi`) and fails with "package.json file does not exist" without root hoisting. Also, `registry` must match the lockfile tarball URLs (`https://registry.npmmirror.com`, set in `.npmrc`) or pnpm 12 fails with `ERR_PNPM_TARBALL_URL_MISMATCH`
1. **Out of Memory during build**: Increase Node memory limit (already set in package.json scripts with `--max-old-space-size`)
2. **ESLint cache issues**: Run `pnpm clean:cache` and reinstall
3. **Type errors**: Run `pnpm typecheck` to identify issues
4. **Playwright tests failing**: Ensure the dev server is running and backend is accessible
5. **Monaco Editor not loading**: Check that `vite-plugin-monaco-editor` is properly configured
6. **Protocol Buffer errors**: Run `pnpm update-proto` to regenerate TypeScript definitions

### Getting Help

- Check the existing code patterns in similar features
- Review the Playwright tests for expected behavior
- Consult the domain terminology section for trading-specific concepts
- Verify element IDs are preserved for Playwright test compatibility
