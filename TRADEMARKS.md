# Naming, Branding & Authenticity Policy / 名称、图标权属与防冒充说明

## English

### 1. Strict Separation Between Code License and Brand Assets

- **Source Code & Text** (`MIT`): All source code, localization files, build scripts, and documentation in this repository are licensed strictly under the standard [MIT License](LICENSE) with **no additional restrictions** on studying, modifying, forking, redistributing, or using the code commercially or non-commercially.
- **Official Icon Artwork** (`All Rights Reserved`): The official SoloSync icon files (`docs/icon.png` and `versions/**/assets/solosync/icon.png`) are **excluded from the MIT License** and remain **All Rights Reserved** by the author (see [REUSE.toml](REUSE.toml) and [LICENSES/LicenseRef-SoloSync-Branding.txt](LICENSES/LicenseRef-SoloSync-Branding.txt)). Unmodified official release JARs may continue to be redistributed in modpacks or mirrors with the embedded icon intact.

### 2. Anti-Impersonation & Origin Distinction

The MIT License grants copyright permissions for the code, not endorsement or identity rights. To protect players from tampered or misleading downloads without restricting your rights under MIT:

1. **No Impersonation or False Endorsement**: Do not present modified builds, forks, repacks, or third-party mirrors as official releases of `Speechlessmanbilibili/SoloSync`, and do not imply endorsement by the original author.
2. **Distinguishing Modified Builds**: When publishing modified builds or independent forks, please replace the official icon artwork (which is excluded from MIT) and use a distinct display name or clearly label the release as an unofficial fork with upstream attribution. This policy does **not** impose extra restrictions on code-level technical identifiers (such as `modId`).
3. **Verifying Official Releases**: Official releases are verified cryptographically via `SHA256SUMS.txt` and GitHub Build Provenance Attestations (`gh attestation verify`). See [SECURITY.md](SECURITY.md) for verification instructions and reporting impersonated builds.

---

## 简体中文

### 1. 代码开源许可与品牌图标权属的清晰边界

- **源代码与文本**（标准 `MIT`）：本仓库内所有源代码、本地化词条、构建脚本与文档均纯粹适用标准 [MIT License](LICENSE)，**不对代码的学习、修改、分支、商用或再分发附加任何额外限制**。
- **官方图标美术资产**（保留全部权利）：SoloSync 官方图标文件（`docs/icon.png` 与 `versions/**/assets/solosync/icon.png`）**不包含在 MIT 授权范围内**，由原作者保留全部权利（详见 [REUSE.toml](REUSE.toml) 与 [LICENSES/LicenseRef-SoloSync-Branding.txt](LICENSES/LicenseRef-SoloSync-Branding.txt)）。在整合包或镜像中分发**未经修改的官方原版 JAR** 时，可完整保留随包内嵌的官方图标。

### 2. 防冒充与来源区分原则

MIT 协议仅授予代码版权许可，不授予代表原作者发布或官方背书的资格。在不减损任何 MIT 代码权利的前提下，为避免玩家误下篡改包或假冒版本：

1. **禁止冒充官方与虚假背书**：不得将修改版构建、派生分支、二次打包产物或第三方搬运渠道伪装为 `Speechlessmanbilibili/SoloSync` 官方版本，亦不得暗示获得原作者官方背书。
2. **区分官方与非官方衍生版**：公开发布修改版或维护独立分支时，请勿复用不在 MIT 范围内的官方图标，并在显示名称或显著说明中清晰标明其为非官方衍生版及上游来源；本说明**不对代码层面的技术标识符（如 `modId`）施加额外限制**。
3. **官方真伪以密码学校验为准**：所有官方发布产物均提供 `SHA256SUMS.txt` 与 GitHub 官方构建来源证明（`gh attestation verify`），详细校验与举报方式请见 [SECURITY.md](SECURITY.md)。
