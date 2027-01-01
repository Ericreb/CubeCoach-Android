# 参与 CubeCoach

请先阅读[开发指南](docs/DEVELOPMENT.md)。当前版本的实景跟练还需要更多手机上的反馈。一次报告聚焦一个现象，尤其欢迎提供能稳定复现误计步、方向错误或无法收录的最短操作序列。

## 报告问题

可把以下内容复制到 GitHub Issue。跳过与问题无关的字段。

```text
版本或提交号、安装方式
手机型号、Android 版本、前置或后置相机
二阶或三阶，AR 还原或虚拟魔方
起始状态和最短复现步骤
期望的提示、实际提示、操作前后剩余步数
出现次数 / 尝试次数，光照、反光或手指遮挡情况
用同一组颜色手动填色能否复现
```

优先提供色格和动作序列。若确实需要图片，请只保留魔方区域，去除人脸、定位信息、通知和设备标识。不要在公开 Issue 中粘贴口令、签名文件或未脱敏的完整日志。涉及安全或隐私的问题，请参阅[安全反馈](SECURITY.md)。

## 提交改动

1. 在独立分支中集中解决一个问题。改动较大时，可以先用 Issue 说明场景和方案。
2. 修复误判时尽量加入一个原本失败的正例和一个容易误判的反例。例如正面半圈完成后应计一步，停在 90° 或拧回原处时不应提前减步。
3. 按[测试表](docs/DEVELOPMENT.md)选择相关测试。在 PR 中列出执行命令、结果、未测项目及原因。界面变化可附脱敏截图，识别改动请区分合成输入、录屏转录和手机实测。
4. 引入外部代码、图片或样本时写明来源、版本和授权范围。不要提交密钥、本机配置、构建输出或未经授权的素材。

文档修订可以只说明更正依据和检查过的链接。涉及旧版本时请标明适用版本，避免把历史测试结果当成本版结果。

## 从你的副本提交 PR

Fork 仓库，在自己的分支上修改，再从该分支向上游的 `main` 提交拉取请求。可以先开草稿，准备好后再请求审阅。维护者会检查差异和测试，可能请你补充信息或调整实现。自动检查通过不会触发合并，最终由 **@Ericreb** 决定是否接纳改动。

提交时请确认你有权按 [GPL-3.0-only](LICENSE) 提供自有改动，第三方材料保留各自许可并补充[来源与声明](THIRD_PARTY_NOTICES.md)。公开提交会包含作者元数据，如需隐藏邮箱，请预先设置 [GitHub 的 noreply 地址](https://docs.github.com/zh/account-and-profile/how-tos/email-preferences/setting-your-commit-email-address)。

## Contributing in English

Fork the repository, work on a branch and open a pull request against upstream `main`. Describe a reproducible case, the intended change, the checks you ran and what remains untested. Include device details for camera issues, but do not attach unredacted footage or logs. See [Security](SECURITY.md) for private reports.

Please contribute your own changes under [GPL-3.0-only](LICENSE) and document the provenance and terms of any third-party material. Passing checks do not trigger a merge. Ericreb makes the final decision.
