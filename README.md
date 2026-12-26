# fxw-s-Industrial-Blocks

Minecraft **1.21.10** / Fabric 模组：外观取自 GregTech（GTNH）机器、会循环播放对应机器运行声的装饰方块，以及工业风的灯具。

## 声音方块

物品栏：`fxw-s-Industrial-Blocks-Sound`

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

## 灯具

物品栏：`fxw-s-Industrial-Blocks-Lighting`

- **高压钠灯**：工地、隧道用的强光灯，向前打出锥形光束，最远 40 格。
  - 创造模式右键设置黄光 / 白光和照射角度（0°、15°、30°、45°、60°、75°、90°，0° 为水平，90° 为垂直向下），灯头随角度转动。
  - 相邻的高压钠灯会在背后连成一排，也会连接灯杆，以及上方、下方、背后的实心方块。
  - 手持高压钠灯点击已有的高压钠灯，会沿用它的朝向、颜色和角度，方便成排摆放。
- **路灯**：装在墙面上的小灯，在前方路面投下光斑。创造模式右键设置黄光 / 白光。墙被拆掉时会掉落。
- **灯杆**：上下相连，立在方块上时出现底座，可与上下左右的高压钠灯相连。
- **灯塔灯**：瘦长的正四棱台，向前后两个方向各射出一道白色强光，最远 384 格，光束约有 1.8° 的扩散。
  - 创造模式右键设置开关和旋转速度（每分钟 0–20 圈，0 为不转）。
  - 光束扫过远处的墙时，墙面按自己的贴图被照亮。白天会变淡。
- **LED 灯管**、**锈蚀的 LED 灯管**：教室、办公室的细长灯，可装在天花板、墙面和地面。
  - 创造模式右键设置光强（0–15）、光色（冷白 / 自然白 / 暖白）、无规则闪烁（模拟电路不良，真实光照一起闪）和旋转 90°。
  - 手持灯管点击已有的同种灯管，会沿用它的方向和设置。

除灯塔的光束外，照明都是真实的方块光，会被方块挡住，也能阻止怪物生成。高压钠灯和路灯的光由光束落点处不可见的 `lamp_light` 方块提供，拆掉灯后自动消失。
原版光照没有颜色，黄 / 白色调由客户端叠加在被照亮的表面上。
灯塔的光束由客户端绘制，不改变方块光，所以扫过的地方仍会生成怪物。只有客户端已加载的区块会被照亮，要看到几百格外的光斑，视距要足够大（200 格约需 13 区块以上）；灯塔本身所在的区块也要在视距内。
设置都保存在方块状态里，命令也能用，例如 `/setblock ~ ~ ~ fxw-s-industrial-blocks:high_pressure_sodium_lamp[facing=south,angle=60,color=white]`。

### Sodium 与光影

- **Sodium**：外观与原版一致。
- **Iris 光影包**：光影包会替换世界里的着色器，所以开启光影时，灯光的颜色、光锥和光晕改为画在光影合成后的画面上，亮度也相应降低。
  已在 Sodium 0.7.3、Iris 1.9.7 下用 Complementary Reimagined r5.10.1 和 BSL v10.1.10 测试。
  限制：开光影时，这些效果会画在水面、玻璃和雾的上层，隔着浓雾看会比周围略亮。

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

增删方块：改 `tools/generate_assets.py` 里的表和 `SoundBlocks.IDS`，然后重新生成素材（灯具的贴图和模型在 `tools/generate_lighting.py`，会一并生成）：

```bash
python3 tools/generate_assets.py /path/to/GT5-Unofficial
```

## 许可

代码和灯具素材为 MIT。声音方块的贴图和音效来自 GT5-Unofficial（LGPL-3.0-or-later），其中 5 个音效源自 IndustrialCraft 2，
**公开发布前请先看 [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)**。
