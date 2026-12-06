# Security & Authenticity Policy / 安全与防伪说明

## English

### Official Distribution & Verification

Official SoloSync builds are published **exclusively** through:

- GitHub Releases: https://github.com/Speechlessmanbilibili/SoloSync/releases

Every official release starting with `v1.0.1` is built automatically by this repository's GitHub Actions workflow and includes both a `SHA256SUMS.txt` checksum file and signed GitHub Build Provenance Attestations.

To verify that a downloaded JAR is an authentic official build:

```bash
# Verify SHA-256 checksum against SHA256SUMS.txt
sha256sum -c SHA256SUMS.txt

# Verify GitHub Build Provenance Attestation (requires gh)
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

### Reporting Security Issues or Impersonation

If you discover a security vulnerability, malicious repack, or impersonated distribution claiming to be official SoloSync, please report it via:

- GitHub Security Advisories: https://github.com/Speechlessmanbilibili/SoloSync/security/advisories/new
- GitHub Issues (for non-sensitive impersonation reports): https://github.com/Speechlessmanbilibili/SoloSync/issues

---

## 简体中文

### 官方发布渠道与防伪校验

SoloSync 的官方构建产物**仅**通过以下渠道发布：

- GitHub Releases：https://github.com/Speechlessmanbilibili/SoloSync/releases

自 `v1.0.1` 起，每次官方发版均由本仓库的 GitHub Actions 自动构建，同时附带 `SHA256SUMS.txt` 校验文件与 GitHub 官方签发的构建来源证明。

可通过以下命令核验下载的 JAR 是否为本仓库官方原版构建：

```bash
# 依据 SHA256SUMS.txt 校验 SHA-256 哈希
sha256sum -c SHA256SUMS.txt

# 校验 GitHub 构建来源证明（需安装 gh）
gh attestation verify solosync-<mc>-<ver>-<loader>.jar --repo Speechlessmanbilibili/SoloSync
```

### 安全隐患与假冒分发反馈

如发现安全漏洞、恶意二次打包或冒充官方 SoloSync 的第三方分发渠道，请通过以下方式反馈：

- GitHub Security Advisories：https://github.com/Speechlessmanbilibili/SoloSync/security/advisories/new
- GitHub Issues（用于非敏感的假冒分发举报）：https://github.com/Speechlessmanbilibili/SoloSync/issues
