package org.rsmod.content.areas.misc.isleofsouls.configs

import org.rsmod.api.type.builders.enums.EnumBuilder
import org.rsmod.game.type.literal.CacheVarLiteral

/**
 * Overrides the client's Leagues task list (cache enum `5728`, the Raging Echoes list) with the
 * subset of tasks that can be completed on the Isle of Souls: the mining, fishing, cooking,
 * woodcutting, firemaking, smithing, fletching, prayer, herblore and crafting skilling tasks, plus
 * the level, gear and Fight Cave tasks.
 *
 * Values are cache struct ids (see `docs/raging_echoes_tasks.json`). Keys are re-indexed from `0`;
 * progress is tracked by each task's own id (struct param `873`), not by its position in this list.
 *
 * _Not yet verified against a real client: league scripts that display totals may still expect the
 * original list size._
 */
internal object IsleOfSoulsTaskEnums : EnumBuilder() {
    /** Declared before `init`, which reads it. */
    private val FARMING_TASK_STRUCTS =
        listOf(
            1771,
            1772,
            1773,
            1774,
            1775,
            4823,
            2010,
            2287,
            2078,
            5179,
            5143,
            1761,
            1762,
            5801,
            5824,
        )

    /** Declared before `init`, which reads it. */
    private val CLUE_TASK_STRUCTS =
        listOf(
            2605,
            2606,
            2607,
            2608,
            2609,
            2610,
            2611,
            2612,
            2613,
            2614,
            2615,
            2616,
            2617,
            2618,
            2619,
            2620,
            2621,
            2622,
            2624,
            5651,
            5652,
            5653,
            5658,
            5659,
            5660,
            5665,
            5666,
            5667,
            5672,
            5673,
            5674,
            5679,
            5680,
            5681,
        )

    init {
        build<Int, Int>("isle_of_souls_league_tasks") {
            transmit = true
            valLiteral = CacheVarLiteral.STRUCT
            default = -1
            this[0] = 4825
            this[1] = 4826
            this[2] = 1782
            this[3] = 4828
            this[4] = 1788
            this[5] = 1794
            this[6] = 1795
            this[7] = 1833
            this[8] = 1834
            this[9] = 1835
            this[10] = 1840
            this[11] = 1841
            this[12] = 1864
            this[13] = 1865
            this[14] = 2008
            this[15] = 4891
            this[16] = 3816
            this[17] = 5037
            this[18] = 5061
            this[19] = 5969
            this[20] = 5119
            this[21] = 5120
            this[22] = 2164
            this[23] = 2340
            this[24] = 5503
            this[25] = 1783
            this[26] = 4827
            this[27] = 1785
            this[28] = 1789
            this[29] = 1791
            this[30] = 1792
            this[31] = 1796
            this[32] = 1797
            this[33] = 1798
            this[34] = 1799
            this[35] = 1836
            this[36] = 1837
            this[37] = 1838
            this[38] = 1842
            this[39] = 1844
            this[40] = 1845
            this[41] = 1867
            this[42] = 1944
            this[43] = 1945
            this[44] = 4845
            this[45] = 2082
            this[46] = 4892
            this[47] = 2203
            this[48] = 2204
            this[49] = 5153
            this[50] = 2368
            this[51] = 5941
            this[52] = 5118
            this[53] = 5121
            this[54] = 2279
            this[55] = 2331
            this[56] = 2334
            this[57] = 2348
            this[58] = 2356
            this[59] = 2385
            this[60] = 2417
            this[61] = 2457
            this[62] = 2773
            this[63] = 3853
            this[64] = 3854
            this[65] = 3857
            this[66] = 3875
            this[67] = 1188
            this[68] = 1959
            this[69] = 1973
            this[70] = 1980
            this[71] = 1981
            this[72] = 2004
            this[73] = 2011
            this[74] = 2012
            this[75] = 2017
            this[76] = 1786
            this[77] = 1790
            this[78] = 1793
            this[79] = 1800
            this[80] = 1839
            this[81] = 1847
            this[82] = 1870
            this[83] = 1871
            this[84] = 2009
            this[85] = 2083
            this[86] = 2142
            this[87] = 2207
            this[88] = 2280
            this[89] = 5203
            this[90] = 5942
            this[91] = 5009
            this[92] = 5011
            this[93] = 5093
            this[94] = 5094
            this[95] = 5124
            this[96] = 5130
            this[97] = 5713
            this[98] = 2312
            this[99] = 2346
            this[100] = 3897
            this[101] = 5908
            this[102] = 1202
            this[103] = 1946
            this[104] = 1979
            this[105] = 1749
            this[106] = 1750
            this[107] = 1751
            this[108] = 1752
            this[109] = 1753
            this[110] = 1754
            this[111] = 1755
            this[112] = 1756
            this[113] = 1757
            this[114] = 1758
            this[115] = 1759
            this[116] = 1760
            this[117] = 2487
            this[118] = 2499
            this[119] = 5095
            this[120] = 5122
            this[121] = 5125
            this[122] = 5795
            this[123] = 5796
            this[124] = 5797
            this[125] = 5798
            this[126] = 5799
            this[127] = 5800
            this[128] = 5818
            this[129] = 5819
            this[130] = 5820
            this[131] = 5821
            this[132] = 5822
            this[133] = 5823
            this[134] = 2423
            this[135] = 1201
            this[136] = 1950
            this[137] = 2172
            this[138] = 4902
            this[139] = 2639
            this[140] = 2640
            this[141] = 2641
            this[142] = 2644
            this[143] = 1880
            this[144] = 5201
            this[145] = 2635
            this[146] = 2234
            this[147] = 5202
            this[148] = 2690
            this[149] = 2691
            this[150] = 2235
            this[151] = 5783
            this[152] = 5806
            this[153] = 1801
            this[154] = 1802
            this[155] = 1803
            this[156] = 5939
            this[157] = 5103
            this[158] = 5104
            this[159] = 1808
            this[160] = 5106
            this[161] = 5107
            this[162] = 2708
            this[163] = 2709
            this[164] = 5792
            this[165] = 5815
            this[166] = 1806
            this[167] = 5141
            this[168] = 5108
            this[169] = 5110
            this[170] = 5111
            this[171] = 1884
            this[172] = 1885
            this[173] = 1886
            this[174] = 5112
            this[175] = 1221
            this[176] = 1222
            this[177] = 1887
            this[178] = 1888
            this[179] = 4831
            this[180] = 2286
            this[181] = 5212
            this[182] = 1223
            this[183] = 1225
            this[184] = 1890
            this[185] = 2285
            this[186] = 2364
            this[187] = 5927
            this[188] = 5928
            this[189] = 1199
            this[190] = 1200
            this[191] = 1224
            this[192] = 1226
            this[193] = 1892
            this[194] = 2488
            this[195] = 5126
            this[196] = 5127
            this[197] = 2702
            this[198] = 2703
            this[199] = 5789
            this[200] = 5812
            this[201] = 1824
            this[202] = 1825
            this[203] = 1826
            this[204] = 2422
            this[205] = 5096
            this[206] = 1828
            this[207] = 1829
            this[208] = 5097
            this[209] = 2289
            this[210] = 1827
            this[211] = 1830
            this[212] = 1831
            this[213] = 2495
            this[214] = 5098
            this[215] = 5099
            this[216] = 1832
            this[217] = 2706
            this[218] = 2707
            this[219] = 5791
            this[220] = 5814
            this[221] = IsleOfSoulsTaskStructs.ENTER_MINING_GUILD_STRUCT
            this[221] = 2647
            this[222] = 2648
            this[223] = 2649
            this[224] = 2650
            this[225] = 2651
            this[226] = 2652
            this[227] = 2653
            this[228] = 2654
            this[229] = 2655
            this[230] = 2656
            this[231] = 2657
            this[232] = 2658
            this[233] = 2659
            this[234] = 2660
            this[235] = 2661
            this[236] = 2662
            this[237] = 2663
            this[238] = 2664
            this[239] = 2665
            this[240] = 2666
            this[241] = 2667
            this[242] = 2668
            this[243] = 2669
            this[244] = 2670
            this[245] = 2671
            this[246] = 2672
            this[247] = 2673
            this[248] = 2674
            this[249] = 2675
            this[250] = 2676
            this[251] = 2677
            this[252] = 2678
            this[253] = 2679
            this[254] = 2680
            this[255] = 2681
            this[256] = 1894
            this[257] = 1895
            this[258] = 1896
            this[259] = 1897
            this[260] = 1898
            this[261] = 1899
            this[262] = 1900
            this[263] = 1901
            this[264] = 2645
            this[265] = 1924
            this[266] = 2158
            this[267] = 4895
            this[268] = 1905
            this[269] = 1906
            this[270] = 1907
            this[271] = 1910
            this[272] = 1911
            this[273] = 1912
            this[274] = 5218
            this[275] = 1923
            this[276] = 1926
            this[277] = 2067
            this[278] = 1925
            this[279] = 1927
            this[280] = 1928
            this[281] = 2376
            this[282] = 2538
            this[283] = 2539
            this[284] = 2540
            this[285] = 3864
            this[286] = 3817
            this[287] = 5699
            this[288] = 1930
            this[289] = 1931
            this[290] = 2374
            this[291] = 2377
            this[292] = 2068
            this[293] = 2070
            this[294] = 2380
            this[295] = 2692
            this[296] = 5807
            this[297] = 6246
            this[298] = 6247
            this[299] = 6248
            this[300] = 6249
            this[301] = 6250
            this[302] = 6251
            this[303] = 6252
            this[304] = 6253
            this[305] = 6254
            this[306] = 6255
            this[307] = 6256
            this[308] = 6257
            this[309] = 6258
            this[310] = 6259
            this[311] = 6260
            this[312] = 6261
            this[313] = 6262
            this[314] = 6263
            this[315] = 6264
            this[316] = 6265
            this[317] = 6266
            this[318] = 6267
            this[319] = 6268
            this[320] = 6269
            this[321] = 6270
            this[322] = 6271
            this[323] = 2034
            this[324] = 4868
            this[325] = 4869
            this[326] = 5135
            this[327] = 5716
            this[328] = 1764
            this[329] = 4821
            this[330] = 1951
            this[331] = 3795
            this[332] = 5492
            this[333] = 5502
            this[334] = 4820
            this[335] = 4822
            this[336] = 1948
            this[337] = 1949
            this[338] = 1952
            this[339] = 5953
            this[340] = 5176
            this[341] = 3862
            this[342] = 3863
            this[343] = 1205
            this[344] = 1206
            this[345] = 1953
            this[346] = 1954
            this[347] = 1955
            this[348] = 2043
            this[349] = 2044
            this[350] = 2056
            this[351] = 1770
            this[352] = 2020
            this[353] = 2193
            this[354] = 2359
            this[355] = 2420
            this[356] = 2148
            this[357] = 2704
            this[358] = 2705
            this[359] = 5790
            this[360] = 5813
            this[361] = 1872
            this[362] = 1873
            this[363] = 5115
            this[364] = 1875
            this[365] = 4832
            this[366] = 4838
            this[367] = 2013
            this[368] = 2199
            this[369] = 2202
            this[370] = 2367
            this[371] = 2421
            this[372] = 2490
            this[373] = 2491
            this[374] = 2458
            this[375] = 2042
            this[376] = 1877
            this[377] = 4833
            this[378] = 4872
            this[379] = 5204
            this[380] = 2492
            this[381] = 2459
            this[382] = 3860
            this[383] = 5832
            this[384] = 1747
            this[385] = 1748
            this[386] = 5794
            this[387] = 5817
            this[388] = 4830
            this[389] = 5140
            this[390] = 5123
            this[391] = 2460
            this[392] = 3859
            this[393] = 5909
            this[394] = 5911
            this[395] = 2493
            this[396] = 1879
            this[397] = 2277
            this[398] = 2700
            this[399] = 2701
            this[400] = 5788
            this[401] = 5811
            this[402] = 2143
            this[403] = 4888
            this[404] = 2322
            this[405] = 2631
            this[406] = 2633
            this[407] = 2634
            this[408] = 1960
            this[409] = 2022
            this[410] = 2085
            this[411] = 2090
            this[412] = 2094
            this[413] = 2229
            this[414] = 751
            this[415] = 5192
            this[416] = 2508
            this[417] = 5016
            this[418] = 5021
            this[419] = 5035
            this[420] = 2177
            this[421] = 2185
            this[422] = 2197
            this[423] = 2266
            this[424] = 2358
            this[425] = 5714
            this[426] = 5907
            this[427] = 1776
            this[428] = 2046
            this[429] = 2632
            this[430] = 1970
            this[431] = 2031
            this[432] = 2103
            this[433] = 2111
            this[434] = 2116
            this[435] = 2165
            this[436] = 2178
            this[437] = 2227
            this[438] = 2290
            this[439] = 2295
            this[440] = 2311
            this[441] = 2313
            this[442] = 2373
            this[443] = 2427
            this[444] = 2434
            this[445] = 2435
            this[446] = 2500
            this[447] = 2501
            this[448] = 2509
            this[449] = 2512
            this[450] = 5211
            this[451] = 3780
            this[452] = 5077
            this[453] = 5132
            this[454] = 2320
            this[455] = 2339
            this[456] = 1187
            this[457] = 1932
            this[458] = 2052
            this[459] = 2055
            this[460] = 1962
            this[461] = 2036
            this[462] = 2057
            this[463] = 2086
            this[464] = 2213
            this[465] = 2214
            this[466] = 2215
            this[467] = 5148
            this[468] = 2239
            this[469] = 5149
            this[470] = 1811
            this[471] = 5843
            this[472] = 1813
            this[473] = 1815
            this[474] = 5534
            this[475] = 5535
            this[476] = 2426
            this[477] = 5536
            this[478] = 1819
            this[479] = 1820
            this[480] = 1823
            this[481] = 1821
            this[482] = 2710
            this[483] = 1746
            this[484] = 5793
            this[485] = 5816
            this[486] = 3806
            this[487] = 3807
            this[488] = 3808
            this[489] = 2372
            this[490] = 2071
            this[491] = 2077
            this[492] = 2502
            this[493] = 5205
            this[494] = 2510
            this[495] = 5206
            this[496] = 2503
            this[497] = 2507
            this[498] = 2511
            this[499] = 5000
            this[500] = 5717
            this[501] = 5718
            this[502] = 5719
            this[503] = 5720
            this[504] = 5721
            this[505] = 5722
            this[506] = 5723
            this[507] = 5724
            this[508] = 5725
            this[509] = 1966
            this[510] = 1971
            this[511] = 2528
            this[512] = 2205
            this[513] = 5190
            this[514] = 5209
            this[515] = 5001
            this[516] = 5002
            this[517] = 5003
            this[518] = 5210
            // The Gauntlet: complete it, complete the Corrupted one, and 50 and 150 Corrupted
            // completions (their structs are 2028, 2029, 4864 and 4865).
            this[519] = 2028
            this[520] = 2029
            this[521] = 4864
            this[522] = 4865
            // Crystal singing and crystal gear (structs 2024, 2025, 2048, 2051, 5831 and 739).
            this[523] = 2024
            this[524] = 2025
            this[525] = 2048
            this[526] = 2051
            this[527] = 5831
            this[528] = 739
            // Defeat the King Black Dragon (struct 2514).
            this[529] = 2514
            // The Tombs of Amascut tasks (structs 4930, 5943, 4931, 5944, 4972, 4974, 5950, 4976,
            // 4977, 4980).
            this[530] = 4930
            this[531] = 5943
            this[532] = 4931
            this[533] = 5944
            this[534] = 4972
            this[535] = 4974
            this[536] = 5950
            this[537] = 4976
            this[538] = 4977
            this[539] = 4980
            // The Dagannoth Kings: without leaving, each 50 / 150 / 300 times, the four rings and
            // all of them (structs 2101, 4881, 4882, 2118, 2104, 2106, 2109, 2112, 2102).
            this[540] = 2101
            this[541] = 4881
            this[542] = 4882
            this[543] = 2118
            this[544] = 2104
            this[545] = 2106
            this[546] = 2109
            this[547] = 2112
            this[548] = 2102
            // Vorkath: defeat, 50 / 150 / 300 times, 5 without special damage, 15 without leaving
            // (structs 2087, 4878, 4879, 4880, 4877, 2110).
            this[549] = 2087
            this[550] = 4878
            this[551] = 4879
            this[552] = 4880
            this[553] = 4877
            this[554] = 2110
            // The Fortis Colosseum: the teleport, waves 1 / 6 / 12, the bank chest, the fanatic
            // piece and set, 20k / 40k / 58k Glory, the blessed quiver, Sol Heredit 5 and 10 times
            // (structs 3818, 3827, 3828, 3829, 3825, 3833, 3834, 3830-3832, 3835, 3846, 3847).
            this[555] = 3818
            this[556] = 3827
            this[557] = 3828
            this[558] = 3829
            this[559] = 3825
            this[560] = 3833
            this[561] = 3834
            this[562] = 3830
            this[563] = 3831
            this[564] = 3832
            this[565] = 3835
            this[566] = 3846
            this[567] = 3847
            // The Theatre of Blood: the Avernic defender, Sanguinesti staff, Scythe of Vitur, a
            // Justiciar piece and the set, the Ghrazi rapier, 25 / 50 / 100 completions and the two
            // ornament kits on the scythe (structs 2449-2454, 2080, 3888, 2089, 5278, 3876).
            this[568] = 2449
            this[569] = 2450
            this[570] = 2451
            this[571] = 2452
            this[572] = 2453
            this[573] = 2454
            this[574] = 2080
            this[575] = 3888
            this[576] = 2089
            this[577] = 5278
            this[578] = 3876
            // Cerberus: defeat, 50 / 150 / 300 times, the crystal boots, an infernal tool (structs
            // 2315, 5710-5712, 2307, 2275) and the isle's own "before she summons souls".
            this[579] = 2315
            this[580] = 5710
            this[581] = 5711
            this[582] = 5712
            this[583] = 2307
            this[584] = 2275
            this[585] = IsleOfSoulsTaskStructs.CERBERUS_BEFORE_SOULS_STRUCT
            // The Thermonuclear smoke devil: "Equip an Occult Necklace" (struct 2231) and the
            // isle's own 50 / 150 / 300 kills. "Defeat the Thermonuclear Smoke Devil" is key 437.
            this[586] = 2231
            this[587] = IsleOfSoulsTaskStructs.THERMY_KILLS_50_STRUCT
            this[588] = IsleOfSoulsTaskStructs.THERMY_KILLS_150_STRUCT
            this[589] = IsleOfSoulsTaskStructs.THERMY_KILLS_300_STRUCT
            // Clues: "Gain N Unique Items From <tier> Clues" (tasks 41-59, structs 2605-2622 and
            // 2624) and "N <tier> Clue Scrolls" (tasks 148-166, structs 5651-5681).
            for ((key, struct) in CLUE_TASK_STRUCTS.withIndex()) {
                this[590 + key] = struct
            }
            // Farming (tasks 280-285, 516, 779, 576, 858, 703 and the level and XP tasks 270,
            // 271, 1482, 1505).
            for ((key, struct) in FARMING_TASK_STRUCTS.withIndex()) {
                this[624 + key] = struct
            }
            // Echo bosses: "Kill 1 / 2 / 3 unique Echo Bosses" (tasks 1790-1792, structs
            // 1227-1229) and "Kill 25 / 75 Echo Bosses" (tasks 1796-1797, structs 1765-1766).
            this[639] = 1227
            this[640] = 1228
            this[641] = 1229
            this[642] = 1765
            this[643] = 1766
            // The Hespori and its Echo (the isle's own tasks 1876-1880).
            this[644] = IsleOfSoulsTaskStructs.HESPORI_KILL_STRUCT
            this[645] = IsleOfSoulsTaskStructs.HESPORI_BUCKET_STRUCT
            this[646] = IsleOfSoulsTaskStructs.HESPORI_TANGLEROOT_STRUCT
            this[647] = IsleOfSoulsTaskStructs.HESPORI_ECHO_KILL_STRUCT
            this[648] = IsleOfSoulsTaskStructs.HESPORI_REPRISAL_STRUCT
            // The Grotesque Guardians: "Defeat the Grotesque Guardians" (1, 50, 150 times; tasks
            // 949-951, structs 2462, 5198, 5199) and "Equip a Granite Hammer or Granite Ring"
            // (task 934, struct 2443).
            this[649] = 2462
            this[650] = 5198
            this[651] = 5199
            this[652] = 2443
            // The Barrows: "Equip a Piece of any Barrows Armour Set" (task 929, struct 2438),
            // "Loot a Barrows Chest" (932, 2441) and "Equip any Full Barrows Armour Set" (930,
            // 2439).
            this[653] = 2438
            this[654] = 2441
            this[655] = 2439
            // Kraken Cove: "Defeat a Cave Kraken" (task 718, struct 2226), "Defeat the Kraken Boss
            // 50 / 150 / 300 Times" (728-730, structs 5145-5147), "Equip a Trident of the Seas"
            // (722, 2230), "Equip an Abyssal Tentacle" (716, 2224), "Enhance a Trident of the
            // Seas" (720, 2228) and "Craft a Toxic Trident" (545, 2039).
            this[656] = 2226
            this[657] = 5145
            this[658] = 5146
            this[659] = 5147
            this[660] = 2230
            this[661] = 2224
            this[662] = 2228
            this[663] = 2039
            // The Corporeal Beast: "Defeat the Corporeal Beast" (task 1004, struct 2518), 50 / 150
            // / 250 Times (1005-1007, structs 5207, 5208, 2520), "Equip a Blessed Spirit Shield"
            // (1010, 2524), "Equip a Spectral or Arcane Spirit Shield" (1008, 2522) and "Equip an
            // Elysian Spirit Shield" (1009, 2523).
            this[664] = 2518
            this[665] = 5207
            this[666] = 5208
            this[667] = 2520
            this[668] = 2524
            this[669] = 2522
            this[670] = 2523
            // The Alchemical Hydra: 1 / 50 / 150 / 300 kills (tasks 110-113, structs 5566-5569),
            // "Equip Boots of Brimstone" (123, 5601), "Equip Ferocious Gloves" (128, 5606), "Equip
            // a
            // Brimstone Ring" (130, 5608), "Equip a Dragon Hunter Lance" (129, 5607) and "Equip a
            // Bonecrusher necklace" (1069, 3792).
            this[671] = 5566
            this[672] = 5567
            this[673] = 5568
            this[674] = 5569
            this[675] = 5601
            this[676] = 5606
            this[677] = 5608
            this[678] = 5607
            this[679] = 3792
            // Construction: enter (649, struct 749), purchase (356, 1849), plank (358, 4829), a
            // room (357, 1850), a mahogany portal (359, 1852), an oak larder (360, 1853), a gilded
            // altar (570, 2072), a demonic throne (572, 2074), 99 (240, 2696) and 25 / 35 / 50
            // million experience (241, 1467, 1490: structs 2697, 5786, 5809).
            this[680] = 749
            this[681] = 1849
            this[682] = 4829
            this[683] = 1850
            this[684] = 1852
            this[685] = 1853
            this[686] = 2072
            this[687] = 2074
            this[688] = 2696
            this[689] = 2697
            this[690] = 5786
            this[691] = 5809
        }
    }
}
