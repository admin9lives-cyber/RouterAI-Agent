# RouterAI-Agent 0.2.0

Android prototype with router gateway discovery, AI Provider Manager and read-only AutoFix diagnostics.

## AI providers
- Google Gemini REST API
- Groq, OpenRouter and Mistral through OpenAI-compatible Chat Completions
- Cloudflare Workers AI Chat Completions (requires Account ID)

API keys are encrypted with an AES-GCM key held in Android Keystore. Keys are not written to logs. Provider/model access and free-tier limits are controlled by each provider and can change.

## AutoFix status
The current AutoFix module only creates diagnostic proposals. It does not execute router changes, block UDP/443, change DNS/MTU, create backups or rollback.

## Build
Open this folder as an Android Gradle project or use the included Codemagic workflow.
