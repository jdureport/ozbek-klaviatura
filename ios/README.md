# Özbek klaviatura — iPhone

Swift + UIKit, uçinçi tomon kutubxonalarisiz. Luğatlar va şrift Android ilovasi bilan umumiy (`app/src/main/assets`).

- `Umumiy/` — luğat, joylaşuv, tillar, ranglar, alifboga öğiriş
- `Klaviatura/` — klaviatura (app extension)
- `Ilova/` — yoqiş yöriqnomasi va sinov maydoni
- `Sinov/`, `EkranSinov/` — luğat va ekran sinovlari

Loyiha fayli [XcodeGen](https://github.com/yonaskolb/XcodeGen) bilan yaratiladi: `cd ios && xcodegen generate`.
`iphone` şoxiga push qilinganda GitHub Actions ilovani yiğadi, simulyatorda sinaydi va rasmlarni `iphone-rasmlar-…` şoxiga qöyadi.
