package com.wtmt.voicechanger.ui.components

internal data class DisclaimerClause(
    val title: String,
    val body: String
)

internal val WtmDisclaimerClauses: List<DisclaimerClause> = listOf(
    DisclaimerClause(
        title = "1. 非官方本地工具",
        body = "WTMVoiceTool 是一款开源、免费的第三方本地音频文件管理工具，与 Gaijin Entertainment 或 War Thunder Mobile 官方无任何隶属或合作关系。"
    ),
    DisclaimerClause(
        title = "2. 账号与合规风险自担",
        body = "本工具仅对本地 .bank 音频资源进行备份、适配与替换，不读取也不修改游戏可执行程序、配置文件或运行内存。但需注意：War Thunder Mobile 目前尚未开放官方 Mod 接口，替换客户端本地文件可能触及 Gaijin 最终用户许可协议（EULA，https://legal.gaijin.net/eula）第 3.2.2 / 3.2.3 条关于禁止未经授权修改游戏文件、使用未授权第三方修改或绕过技术保护的规定，且官方可能随时调整校验与风控策略。在意账号安全的用户请勿使用；使用前请自行查阅官方条款并审慎评估风险，由此产生的一切后果（包括但不限于客户端异常、文件覆盖或账号限制/永久封禁）均由使用者自行承担。"
    ),
    DisclaimerClause(
        title = "3. 第三方语音包版权与跨端兼容说明",
        body = "本工具不内置、不提供任何游戏音频或第三方语音包资源，所有音频及角色语音素材的版权均归各自原版权方及语音包制作者所有。转换或使用他人制作的 PC 端游或手游语音包仅限个人本地自用；如需二次分享或公开发布，请先获得相关授权并保留署名，严禁用于任何商业倒卖行为，相关版权责任由使用者自行承担。此外，PC 端游语音包适配属于本工具提供的跨端移植功能，与端游语言包原作者无关；不保证每一个端游语音包都能成功导入并正常使用，可能会出现部分语音缺失、不生效或游戏更新导致失效等问题，请统一在本工具 GitHub 仓库或交流群内反馈，切勿因此打扰端游语言包原作者。"
    ),
    DisclaimerClause(
        title = "4. 高权限操作与数据安全",
        body = "Root、Shizuku 与内置无线 ADB 权限仅用于读写您指定的游戏音频目录。请勿将自定义目标路径指向系统目录或个人重要文件夹，避免误覆盖或误清理造成数据损失。"
    ),
    DisclaimerClause(
        title = "5. 开源协议与无担保声明",
        body = "本软件基于 GNU GPL-3.0 协议完全免费开源，按「现状」提供，不附带任何明示或默示的适用性担保；请勿轻信任何付费倒卖渠道，请前往官方 GitHub 仓库免费获取。"
    )
)
