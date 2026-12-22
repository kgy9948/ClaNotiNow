// ClaNotiNow 부팅 애니메이션 장면 (NowKit/Boot/gen_boot.py 가 만든 파일. 고치려면 거기서)
package com.namulabs.clanotinow

internal object BootScene {
    const val LIGHT = 0xFF4CC882.toInt()
    const val DARK = 0xFF1E8A4E.toInt()
    const val MS = 980f
    val PARTS = arrayOf(
        "S|M39,68c3,-3 4,-6 4,-11v-4a11,11 0 0,1 22,0v4c0,5 1,8 4,11|y 60 380 -26 0 b;p 54 42;sh 470 900 15",
        "S|M37,68H71|y 60 380 -26 0 b;p 54 42;sh 470 900 15",
        "S|M50,75H58|a 260 380 0 1;p 54 42;sh 500 940 24",
        "F|M65.0,36.5a6.5,6.5 0 1,0 13.0,0a6.5,6.5 0 1,0 -13.0,0z|p 71.5 36.5;s 600 820 0 1 b",
        "W|620",
    )
}
