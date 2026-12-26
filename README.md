# fxw-s-Industrial-Blocks

Minecraft **1.21.10** / Fabric 模组：外观取自 GregTech（GTNH）机器、会循环播放对应机器运行声的装饰方块。

## 功能

- 67 个声音方块，每种机器循环音对应一个，例如 *Assembler Sound Block*、*Electric Blast Furnace Sound Block*。
- 贴图取自 GT5-Unofficial 中对应多方块主机，停止和运行时不同，运行指示会发光；主面朝向放置者。
- **创造模式**下右键打开设置界面（生存、冒险、旁观模式打不开，服务端也会校验）：

  | 设置 | 范围 | 默认 |
  |---|---|---|
  | 开关 | 开 / 关 | 开 |
  | 传播距离 | 1–128 格，到该距离时衰减为无声 | 16 |
  | 音量 | 0–100% | 100% |
  | 音调 | 50–200% | 100% |
  | 红石控制 | 忽略 / 有信号时运行 / 无信号时运行 | 忽略 |

- 声音属于“方块”音量分类。

## Sound Physics Remastered 联动

可选，装上即生效，设置界面底部会显示联动状态。

- SPR 只在声音开始播放时计算一次遮挡和混响。本模组会在循环音播放期间持续重新计算，所以走到墙后、关门时声音会随之变闷。
- 所有音效都已转为单声道，SPR 才能对它们做定位和遮挡。
- SPR 里打开 `update_moving_sounds` 时由它自己更新，本模组不重复计算；`attenuation_factor` 也会被遵守。
- 每个循环音都注册为独立的声音事件，可在 SPR 的 sound rate 配置里单独关闭。

## 构建

需要 JDK 21。

```bash
./gradlew build
```

成品在 `build/libs/`。运行时需要 Fabric Loader 和 Fabric API。

客户端自动测试（会启动真实客户端）：

```bash
./gradlew runClientGameTest
```

连同 Sound Physics Remastered 一起测试：

```bash
./gradlew runClientGameTest -PsoundPhysics
```

增删方块：改 `tools/generate_assets.py` 里的表和 `SoundBlocks.IDS`，然后重新生成素材：

```bash
python3 tools/generate_assets.py /path/to/GT5-Unofficial
```

## 许可

代码为 MIT。贴图和音效来自 GT5-Unofficial（LGPL-3.0-or-later），其中 5 个音效源自 IndustrialCraft 2，
**公开发布前请先看 [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)**。
