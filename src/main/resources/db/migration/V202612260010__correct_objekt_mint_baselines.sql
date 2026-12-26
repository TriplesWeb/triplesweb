-- 2026-11-24 전환 때 가져온 기준 수량에는 이전에 스핀으로 없어진 카드 등이 빠져 있었다.
-- 2026-12-26 objekt.top 수량에서 저장된 신규 민팅과 대기 중인 민팅을 뺀 값으로 기준 수량을 올린다.

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'atom01-chaeyeon-101a' THEN 315
    WHEN 'atom01-chaeyeon-101z' THEN 970
    WHEN 'atom01-chaeyeon-102a' THEN 310
    WHEN 'atom01-chaeyeon-102z' THEN 989
    WHEN 'atom01-chaeyeon-103a' THEN 313
    WHEN 'atom01-chaeyeon-103z' THEN 992
    WHEN 'atom01-chaeyeon-104a' THEN 355
    WHEN 'atom01-chaeyeon-104z' THEN 944
    WHEN 'atom01-chaeyeon-105a' THEN 331
    WHEN 'atom01-chaeyeon-105z' THEN 991
    WHEN 'atom01-chaeyeon-106a' THEN 325
    WHEN 'atom01-chaeyeon-106z' THEN 1073
    WHEN 'atom01-chaeyeon-107a' THEN 312
    WHEN 'atom01-chaeyeon-107z' THEN 950
    WHEN 'atom01-chaeyeon-108a' THEN 325
    WHEN 'atom01-chaeyeon-108z' THEN 1018
    WHEN 'atom01-chaeyeon-109a' THEN 151
    WHEN 'atom01-chaeyeon-109z' THEN 850
    WHEN 'atom01-chaeyeon-110a' THEN 152
    WHEN 'atom01-chaeyeon-110z' THEN 805
    WHEN 'atom01-chaeyeon-111a' THEN 157
    WHEN 'atom01-chaeyeon-111z' THEN 869
    WHEN 'atom01-chaeyeon-112a' THEN 170
    WHEN 'atom01-chaeyeon-112z' THEN 828
    WHEN 'atom01-chaeyeon-113a' THEN 152
    WHEN 'atom01-chaeyeon-113z' THEN 818
    WHEN 'atom01-chaeyeon-114a' THEN 161
    WHEN 'atom01-chaeyeon-114z' THEN 752
    WHEN 'atom01-chaeyeon-115a' THEN 149
    WHEN 'atom01-chaeyeon-115z' THEN 799
    WHEN 'atom01-chaeyeon-116a' THEN 151
    WHEN 'atom01-chaeyeon-116z' THEN 734
    WHEN 'atom01-chaeyeon-117a' THEN 94
    WHEN 'atom01-chaeyeon-117z' THEN 586
    WHEN 'atom01-chaeyeon-118a' THEN 87
    WHEN 'atom01-chaeyeon-118z' THEN 618
    WHEN 'atom01-chaeyeon-119a' THEN 84
    WHEN 'atom01-chaeyeon-119z' THEN 576
    WHEN 'atom01-chaeyeon-120z' THEN 580
    WHEN 'atom01-chaeyeon-201z' THEN 254
    WHEN 'atom01-chaeyeon-202z' THEN 285
    WHEN 'atom01-chaeyeon-216z' THEN 199
    WHEN 'atom01-chaeyeon-217z' THEN 166
    WHEN 'atom01-chaeyeon-219z' THEN 192
    WHEN 'atom01-chaeyeon-318z' THEN 282
    WHEN 'atom01-chaeyeon-319z' THEN 356
    WHEN 'atom01-chaeyeon-329z' THEN 333
    WHEN 'atom01-chaeyeon-331z' THEN 1149
    WHEN 'atom01-chaeyeon-332z' THEN 968
    WHEN 'atom01-chaeyeon-333z' THEN 1042
    WHEN 'atom01-chaeyeon-336z' THEN 118
    WHEN 'atom01-chaeyeon-338z' THEN 52
    WHEN 'atom01-dahyun-101z' THEN 520
    WHEN 'atom01-dahyun-102z' THEN 562
    WHEN 'atom01-dahyun-103a' THEN 29
    WHEN 'atom01-dahyun-103z' THEN 481
    WHEN 'atom01-dahyun-104a' THEN 35
    WHEN 'atom01-dahyun-104z' THEN 506
    WHEN 'atom01-dahyun-105a' THEN 35
    WHEN 'atom01-dahyun-105z' THEN 492
    WHEN 'atom01-dahyun-106z' THEN 551
    WHEN 'atom01-dahyun-107z' THEN 538
    WHEN 'atom01-dahyun-108z' THEN 562
    WHEN 'atom01-dahyun-109z' THEN 469
    WHEN 'atom01-dahyun-110a' THEN 32
    WHEN 'atom01-dahyun-110z' THEN 457
    WHEN 'atom01-dahyun-111a' THEN 31
    WHEN 'atom01-dahyun-111z' THEN 484
    WHEN 'atom01-dahyun-112z' THEN 473
    WHEN 'atom01-dahyun-113a' THEN 31
    WHEN 'atom01-dahyun-113z' THEN 422
    WHEN 'atom01-dahyun-114a' THEN 35
    WHEN 'atom01-dahyun-114z' THEN 453
    WHEN 'atom01-dahyun-115z' THEN 447
    WHEN 'atom01-dahyun-116a' THEN 32
    WHEN 'atom01-dahyun-116z' THEN 438
    WHEN 'atom01-dahyun-117z' THEN 510
    WHEN 'atom01-dahyun-118z' THEN 513
    WHEN 'atom01-dahyun-119z' THEN 551
    WHEN 'atom01-dahyun-120a' THEN 90
    WHEN 'atom01-dahyun-120z' THEN 518
    WHEN 'atom01-dahyun-201z' THEN 148
    WHEN 'atom01-dahyun-216z' THEN 108
    WHEN 'atom01-dahyun-219z' THEN 155
    WHEN 'atom01-dahyun-331z' THEN 1121
    WHEN 'atom01-dahyun-332z' THEN 954
    WHEN 'atom01-dahyun-333z' THEN 1001
    WHEN 'atom01-dahyun-336z' THEN 107
    WHEN 'atom01-dahyun-337z' THEN 55
    WHEN 'atom01-hyerin-101a' THEN 366
    WHEN 'atom01-hyerin-101z' THEN 1190
    WHEN 'atom01-hyerin-102a' THEN 358
    WHEN 'atom01-hyerin-102z' THEN 1168
    WHEN 'atom01-hyerin-103a' THEN 385
    WHEN 'atom01-hyerin-103z' THEN 1220
    WHEN 'atom01-hyerin-104a' THEN 383
    WHEN 'atom01-hyerin-104z' THEN 1141
    WHEN 'atom01-hyerin-105a' THEN 372
    WHEN 'atom01-hyerin-105z' THEN 1142
    WHEN 'atom01-hyerin-106a' THEN 359
    WHEN 'atom01-hyerin-106z' THEN 1185
    WHEN 'atom01-hyerin-107a' THEN 362
    WHEN 'atom01-hyerin-107z' THEN 1140
    WHEN 'atom01-hyerin-108a' THEN 364
    WHEN 'atom01-hyerin-108z' THEN 1154
    WHEN 'atom01-hyerin-109a' THEN 204
    WHEN 'atom01-hyerin-109z' THEN 857
    WHEN 'atom01-hyerin-110a' THEN 198
    WHEN 'atom01-hyerin-110z' THEN 849
    WHEN 'atom01-hyerin-111a' THEN 190
    WHEN 'atom01-hyerin-111z' THEN 846
    WHEN 'atom01-hyerin-112a' THEN 190
    WHEN 'atom01-hyerin-112z' THEN 870
    WHEN 'atom01-hyerin-113a' THEN 194
    WHEN 'atom01-hyerin-113z' THEN 814
    WHEN 'atom01-hyerin-114a' THEN 198
    WHEN 'atom01-hyerin-114z' THEN 893
    WHEN 'atom01-hyerin-115a' THEN 184
    WHEN 'atom01-hyerin-115z' THEN 830
    WHEN 'atom01-hyerin-116a' THEN 206
    WHEN 'atom01-hyerin-116z' THEN 870
    WHEN 'atom01-hyerin-117a' THEN 90
    WHEN 'atom01-hyerin-117z' THEN 922
    WHEN 'atom01-hyerin-118a' THEN 81
    WHEN 'atom01-hyerin-118z' THEN 890
    WHEN 'atom01-hyerin-119a' THEN 92
    WHEN 'atom01-hyerin-119z' THEN 897
    WHEN 'atom01-hyerin-120a' THEN 88
    WHEN 'atom01-hyerin-120z' THEN 879
    WHEN 'atom01-hyerin-202z' THEN 330
    WHEN 'atom01-hyerin-207a' THEN 994
    WHEN 'atom01-hyerin-208a' THEN 1011
    WHEN 'atom01-hyerin-210a' THEN 978
    WHEN 'atom01-hyerin-216z' THEN 186
    WHEN 'atom01-hyerin-217z' THEN 188
    WHEN 'atom01-hyerin-303z' THEN 82
    WHEN 'atom01-hyerin-318z' THEN 310
    WHEN 'atom01-hyerin-319z' THEN 336
    WHEN 'atom01-hyerin-329z' THEN 354
    WHEN 'atom01-hyerin-331z' THEN 1075
    WHEN 'atom01-hyerin-332z' THEN 1029
    WHEN 'atom01-hyerin-333z' THEN 976
    WHEN 'atom01-hyerin-335z' THEN 96
    WHEN 'atom01-jiwoo-101a' THEN 332
    WHEN 'atom01-jiwoo-101z' THEN 1122
    WHEN 'atom01-jiwoo-102a' THEN 331
    WHEN 'atom01-jiwoo-102z' THEN 1142
    WHEN 'atom01-jiwoo-103a' THEN 309
    WHEN 'atom01-jiwoo-103z' THEN 1109
    WHEN 'atom01-jiwoo-104a' THEN 353
    WHEN 'atom01-jiwoo-104z' THEN 1097
    WHEN 'atom01-jiwoo-105a' THEN 339
    WHEN 'atom01-jiwoo-105z' THEN 1115
    WHEN 'atom01-jiwoo-106a' THEN 355
    WHEN 'atom01-jiwoo-106z' THEN 1124
    WHEN 'atom01-jiwoo-107a' THEN 333
    WHEN 'atom01-jiwoo-107z' THEN 1144
    WHEN 'atom01-jiwoo-108a' THEN 324
    WHEN 'atom01-jiwoo-108z' THEN 1076
    WHEN 'atom01-jiwoo-109a' THEN 172
    WHEN 'atom01-jiwoo-109z' THEN 849
    WHEN 'atom01-jiwoo-110a' THEN 186
    WHEN 'atom01-jiwoo-110z' THEN 846
    WHEN 'atom01-jiwoo-111a' THEN 187
    WHEN 'atom01-jiwoo-111z' THEN 880
    WHEN 'atom01-jiwoo-112a' THEN 176
    WHEN 'atom01-jiwoo-112z' THEN 823
    WHEN 'atom01-jiwoo-113a' THEN 183
    WHEN 'atom01-jiwoo-113z' THEN 865
    WHEN 'atom01-jiwoo-114a' THEN 185
    WHEN 'atom01-jiwoo-114z' THEN 857
    WHEN 'atom01-jiwoo-115a' THEN 178
    WHEN 'atom01-jiwoo-115z' THEN 932
    WHEN 'atom01-jiwoo-116a' THEN 170
    WHEN 'atom01-jiwoo-116z' THEN 790
    WHEN 'atom01-jiwoo-117z' THEN 586
    WHEN 'atom01-jiwoo-118a' THEN 86
    WHEN 'atom01-jiwoo-118z' THEN 584
    WHEN 'atom01-jiwoo-119z' THEN 565
    WHEN 'atom01-jiwoo-120z' THEN 556
    WHEN 'atom01-jiwoo-201z' THEN 294
    WHEN 'atom01-jiwoo-317z' THEN 283
    WHEN 'atom01-jiwoo-318z' THEN 304
    WHEN 'atom01-jiwoo-329z' THEN 335
    WHEN 'atom01-jiwoo-331z' THEN 1092
    WHEN 'atom01-jiwoo-332z' THEN 1004
    WHEN 'atom01-jiwoo-333z' THEN 1033
    WHEN 'atom01-kaede-101z' THEN 786
    WHEN 'atom01-kaede-102a' THEN 35
    WHEN 'atom01-kaede-102z' THEN 792
    WHEN 'atom01-kaede-103z' THEN 772
    WHEN 'atom01-kaede-104z' THEN 762
    WHEN 'atom01-kaede-105a' THEN 36
    WHEN 'atom01-kaede-105z' THEN 772
    WHEN 'atom01-kaede-106a' THEN 34
    WHEN 'atom01-kaede-106z' THEN 805
    WHEN 'atom01-kaede-107a' THEN 33
    WHEN 'atom01-kaede-107z' THEN 772
    WHEN 'atom01-kaede-108z' THEN 751
    WHEN 'atom01-kaede-109z' THEN 487
    WHEN 'atom01-kaede-110z' THEN 506
    WHEN 'atom01-kaede-111z' THEN 518
    WHEN 'atom01-kaede-112a' THEN 28
    WHEN 'atom01-kaede-112z' THEN 531
    WHEN 'atom01-kaede-113z' THEN 510
    WHEN 'atom01-kaede-114z' THEN 505
    WHEN 'atom01-kaede-115a' THEN 34
    WHEN 'atom01-kaede-115z' THEN 514
    WHEN 'atom01-kaede-116z' THEN 509
    WHEN 'atom01-kaede-117a' THEN 88
    WHEN 'atom01-kaede-117z' THEN 533
    WHEN 'atom01-kaede-118z' THEN 597
    WHEN 'atom01-kaede-119z' THEN 593
    WHEN 'atom01-kaede-120z' THEN 591
    WHEN 'atom01-kaede-317z' THEN 424
    WHEN 'atom01-kaede-318z' THEN 574
    WHEN 'atom01-kaede-319z' THEN 913
    WHEN 'atom01-kaede-329z' THEN 332
    WHEN 'atom01-kaede-331z' THEN 1175
    WHEN 'atom01-kaede-332z' THEN 975
    WHEN 'atom01-kaede-333z' THEN 1001
    WHEN 'atom01-kaede-336z' THEN 112
    WHEN 'atom01-kaede-337z' THEN 52
    WHEN 'atom01-nakyoung-101a' THEN 236
    WHEN 'atom01-nakyoung-101z' THEN 930
    WHEN 'atom01-nakyoung-102a' THEN 235
    WHEN 'atom01-nakyoung-102z' THEN 938
    WHEN 'atom01-nakyoung-103a' THEN 235
    WHEN 'atom01-nakyoung-103z' THEN 946
    WHEN 'atom01-nakyoung-104a' THEN 205
    WHEN 'atom01-nakyoung-104z' THEN 965
    WHEN 'atom01-nakyoung-105a' THEN 269
    WHEN 'atom01-nakyoung-105z' THEN 979
    WHEN 'atom01-nakyoung-106a' THEN 228
    WHEN 'atom01-nakyoung-106z' THEN 932
    WHEN 'atom01-nakyoung-107a' THEN 242
    WHEN 'atom01-nakyoung-107z' THEN 1033
    WHEN 'atom01-nakyoung-108a' THEN 251
    WHEN 'atom01-nakyoung-108z' THEN 961
    WHEN 'atom01-nakyoung-109a' THEN 186
    WHEN 'atom01-nakyoung-109z' THEN 1031
    WHEN 'atom01-nakyoung-110a' THEN 206
    WHEN 'atom01-nakyoung-110z' THEN 990
    WHEN 'atom01-nakyoung-111a' THEN 192
    WHEN 'atom01-nakyoung-111z' THEN 959
    WHEN 'atom01-nakyoung-112a' THEN 199
    WHEN 'atom01-nakyoung-112z' THEN 941
    WHEN 'atom01-nakyoung-113a' THEN 211
    WHEN 'atom01-nakyoung-113z' THEN 1033
    WHEN 'atom01-nakyoung-114a' THEN 208
    WHEN 'atom01-nakyoung-114z' THEN 1036
    WHEN 'atom01-nakyoung-115a' THEN 220
    WHEN 'atom01-nakyoung-115z' THEN 976
    WHEN 'atom01-nakyoung-116a' THEN 203
    WHEN 'atom01-nakyoung-116z' THEN 972
    WHEN 'atom01-nakyoung-117z' THEN 809
    WHEN 'atom01-nakyoung-118z' THEN 777
    WHEN 'atom01-nakyoung-119z' THEN 777
    WHEN 'atom01-nakyoung-120a' THEN 85
    WHEN 'atom01-nakyoung-120z' THEN 833
    WHEN 'atom01-nakyoung-202a' THEN 22
    WHEN 'atom01-nakyoung-208a' THEN 1030
    WHEN 'atom01-nakyoung-209a' THEN 1045
    WHEN 'atom01-nakyoung-210a' THEN 1015
    WHEN 'atom01-nakyoung-211a' THEN 358
    WHEN 'atom01-nakyoung-216z' THEN 249
    WHEN 'atom01-nakyoung-317z' THEN 278
    WHEN 'atom01-nakyoung-318z' THEN 315
    WHEN 'atom01-nakyoung-319z' THEN 392
    WHEN 'atom01-nakyoung-329z' THEN 353
    WHEN 'atom01-nakyoung-331z' THEN 1131
    WHEN 'atom01-nakyoung-332z' THEN 955
    WHEN 'atom01-nakyoung-333z' THEN 994
    WHEN 'atom01-nakyoung-337z' THEN 52
    WHEN 'atom01-seoyeon-101a' THEN 365
    WHEN 'atom01-seoyeon-101z' THEN 1319
    WHEN 'atom01-seoyeon-102a' THEN 382
    WHEN 'atom01-seoyeon-102z' THEN 1360
    WHEN 'atom01-seoyeon-103a' THEN 350
    WHEN 'atom01-seoyeon-103z' THEN 1408
    WHEN 'atom01-seoyeon-104a' THEN 356
    WHEN 'atom01-seoyeon-104z' THEN 1378
    WHEN 'atom01-seoyeon-105a' THEN 354
    WHEN 'atom01-seoyeon-105z' THEN 1339
    WHEN 'atom01-seoyeon-106a' THEN 368
    WHEN 'atom01-seoyeon-106z' THEN 1433
    WHEN 'atom01-seoyeon-107a' THEN 339
    WHEN 'atom01-seoyeon-107z' THEN 1356
    WHEN 'atom01-seoyeon-108a' THEN 368
    WHEN 'atom01-seoyeon-108z' THEN 1445
    WHEN 'atom01-seoyeon-109a' THEN 173
    WHEN 'atom01-seoyeon-109z' THEN 824
    WHEN 'atom01-seoyeon-110a' THEN 164
    WHEN 'atom01-seoyeon-110z' THEN 783
    WHEN 'atom01-seoyeon-111a' THEN 180
    WHEN 'atom01-seoyeon-111z' THEN 826
    WHEN 'atom01-seoyeon-112a' THEN 176
    WHEN 'atom01-seoyeon-112z' THEN 799
    WHEN 'atom01-seoyeon-113a' THEN 180
    WHEN 'atom01-seoyeon-113z' THEN 819
    WHEN 'atom01-seoyeon-114a' THEN 168
    WHEN 'atom01-seoyeon-114z' THEN 834
    WHEN 'atom01-seoyeon-115a' THEN 186
    WHEN 'atom01-seoyeon-115z' THEN 789
    WHEN 'atom01-seoyeon-116a' THEN 178
    WHEN 'atom01-seoyeon-116z' THEN 824
    WHEN 'atom01-seoyeon-117z' THEN 737
    WHEN 'atom01-seoyeon-118z' THEN 723
    WHEN 'atom01-seoyeon-119z' THEN 677
    WHEN 'atom01-seoyeon-120a' THEN 93
    WHEN 'atom01-seoyeon-120z' THEN 712
    WHEN 'atom01-seoyeon-219z' THEN 242
    WHEN 'atom01-seoyeon-331z' THEN 1081
    WHEN 'atom01-seoyeon-332z' THEN 1027
    WHEN 'atom01-seoyeon-333z' THEN 1055
    WHEN 'atom01-seoyeon-338z' THEN 59
    WHEN 'atom01-soomin-101a' THEN 216
    WHEN 'atom01-soomin-101z' THEN 832
    WHEN 'atom01-soomin-102a' THEN 195
    WHEN 'atom01-soomin-102z' THEN 853
    WHEN 'atom01-soomin-103a' THEN 213
    WHEN 'atom01-soomin-103z' THEN 850
    WHEN 'atom01-soomin-104a' THEN 205
    WHEN 'atom01-soomin-104z' THEN 848
    WHEN 'atom01-soomin-105a' THEN 212
    WHEN 'atom01-soomin-105z' THEN 917
    WHEN 'atom01-soomin-106a' THEN 204
    WHEN 'atom01-soomin-106z' THEN 902
    WHEN 'atom01-soomin-107a' THEN 209
    WHEN 'atom01-soomin-107z' THEN 861
    WHEN 'atom01-soomin-108z' THEN 898
    WHEN 'atom01-soomin-109a' THEN 162
    WHEN 'atom01-soomin-109z' THEN 898
    WHEN 'atom01-soomin-110a' THEN 156
    WHEN 'atom01-soomin-110z' THEN 889
    WHEN 'atom01-soomin-111a' THEN 113
    WHEN 'atom01-soomin-111z' THEN 894
    WHEN 'atom01-soomin-112a' THEN 183
    WHEN 'atom01-soomin-112z' THEN 875
    WHEN 'atom01-soomin-113a' THEN 160
    WHEN 'atom01-soomin-113z' THEN 906
    WHEN 'atom01-soomin-114a' THEN 157
    WHEN 'atom01-soomin-114z' THEN 870
    WHEN 'atom01-soomin-115a' THEN 165
    WHEN 'atom01-soomin-115z' THEN 922
    WHEN 'atom01-soomin-116a' THEN 148
    WHEN 'atom01-soomin-116z' THEN 862
    WHEN 'atom01-soomin-117z' THEN 584
    WHEN 'atom01-soomin-118a' THEN 86
    WHEN 'atom01-soomin-118z' THEN 577
    WHEN 'atom01-soomin-119z' THEN 550
    WHEN 'atom01-soomin-120z' THEN 548
    WHEN 'atom01-soomin-219z' THEN 175
    WHEN 'atom01-soomin-317z' THEN 302
    WHEN 'atom01-soomin-318z' THEN 313
    WHEN 'atom01-soomin-319z' THEN 363
    WHEN 'atom01-soomin-329z' THEN 338
    WHEN 'atom01-soomin-331z' THEN 1160
    WHEN 'atom01-soomin-332z' THEN 988
    WHEN 'atom01-soomin-333z' THEN 1010
    WHEN 'atom01-tokyohaus-000z' THEN 161
    WHEN 'atom01-yooyeon-101a' THEN 390
    WHEN 'atom01-yooyeon-101z' THEN 1203
    WHEN 'atom01-yooyeon-102a' THEN 388
    WHEN 'atom01-yooyeon-102z' THEN 1153
    WHEN 'atom01-yooyeon-103a' THEN 405
    WHEN 'atom01-yooyeon-103z' THEN 1148
    WHEN 'atom01-yooyeon-104a' THEN 392
    WHEN 'atom01-yooyeon-104z' THEN 1139
    WHEN 'atom01-yooyeon-105a' THEN 376
    WHEN 'atom01-yooyeon-105z' THEN 1120
    WHEN 'atom01-yooyeon-106a' THEN 403
    WHEN 'atom01-yooyeon-106z' THEN 1111
    WHEN 'atom01-yooyeon-107a' THEN 390
    WHEN 'atom01-yooyeon-107z' THEN 1129
    WHEN 'atom01-yooyeon-108a' THEN 382
    WHEN 'atom01-yooyeon-108z' THEN 1103
    WHEN 'atom01-yooyeon-109a' THEN 207
    WHEN 'atom01-yooyeon-109z' THEN 956
    WHEN 'atom01-yooyeon-110a' THEN 202
    WHEN 'atom01-yooyeon-110z' THEN 977
    WHEN 'atom01-yooyeon-111a' THEN 226
    WHEN 'atom01-yooyeon-111z' THEN 1010
    WHEN 'atom01-yooyeon-112a' THEN 220
    WHEN 'atom01-yooyeon-112z' THEN 974
    WHEN 'atom01-yooyeon-113z' THEN 1004
    WHEN 'atom01-yooyeon-114a' THEN 210
    WHEN 'atom01-yooyeon-114z' THEN 949
    WHEN 'atom01-yooyeon-115a' THEN 211
    WHEN 'atom01-yooyeon-115z' THEN 990
    WHEN 'atom01-yooyeon-116a' THEN 212
    WHEN 'atom01-yooyeon-116z' THEN 995
    WHEN 'atom01-yooyeon-117z' THEN 1144
    WHEN 'atom01-yooyeon-118z' THEN 1197
    WHEN 'atom01-yooyeon-119z' THEN 1147
    WHEN 'atom01-yooyeon-120a' THEN 89
    WHEN 'atom01-yooyeon-120z' THEN 1146
    WHEN 'atom01-yooyeon-201z' THEN 327
    WHEN 'atom01-yooyeon-207a' THEN 1041
    WHEN 'atom01-yooyeon-208a' THEN 1009
    WHEN 'atom01-yooyeon-209a' THEN 1031
    WHEN 'atom01-yooyeon-210a' THEN 996
    WHEN 'atom01-yooyeon-211a' THEN 369
    WHEN 'atom01-yooyeon-218z' THEN 304
    WHEN 'atom01-yooyeon-219z' THEN 300
    WHEN 'atom01-yooyeon-302z' THEN 30
    WHEN 'atom01-yooyeon-317z' THEN 257
    WHEN 'atom01-yooyeon-318z' THEN 315
    WHEN 'atom01-yooyeon-319z' THEN 377
    WHEN 'atom01-yooyeon-331z' THEN 1149
    WHEN 'atom01-yooyeon-332z' THEN 1055
    WHEN 'atom01-yooyeon-333z' THEN 1013
    WHEN 'atom01-yubin-101a' THEN 245
    WHEN 'atom01-yubin-101z' THEN 827
    WHEN 'atom01-yubin-102a' THEN 302
    WHEN 'atom01-yubin-102z' THEN 804
    WHEN 'atom01-yubin-103a' THEN 264
    WHEN 'atom01-yubin-103z' THEN 796
    WHEN 'atom01-yubin-104a' THEN 280
    WHEN 'atom01-yubin-104z' THEN 827
    WHEN 'atom01-yubin-105a' THEN 279
    WHEN 'atom01-yubin-105z' THEN 813
    WHEN 'atom01-yubin-106a' THEN 262
    WHEN 'atom01-yubin-106z' THEN 843
    WHEN 'atom01-yubin-107a' THEN 242
    WHEN 'atom01-yubin-107z' THEN 854
    WHEN 'atom01-yubin-108a' THEN 259
    WHEN 'atom01-yubin-108z' THEN 777
    WHEN 'atom01-yubin-109a' THEN 217
    WHEN 'atom01-yubin-109z' THEN 1113
    WHEN 'atom01-yubin-110a' THEN 205
    WHEN 'atom01-yubin-110z' THEN 1121
    WHEN 'atom01-yubin-111a' THEN 215
    WHEN 'atom01-yubin-111z' THEN 1014
    WHEN 'atom01-yubin-112a' THEN 192
    WHEN 'atom01-yubin-112z' THEN 1069
    WHEN 'atom01-yubin-113a' THEN 212
    WHEN 'atom01-yubin-113z' THEN 1048
    WHEN 'atom01-yubin-114a' THEN 219
    WHEN 'atom01-yubin-114z' THEN 1059
    WHEN 'atom01-yubin-115a' THEN 204
    WHEN 'atom01-yubin-115z' THEN 1043
    WHEN 'atom01-yubin-116a' THEN 227
    WHEN 'atom01-yubin-116z' THEN 1049
    WHEN 'atom01-yubin-117z' THEN 851
    WHEN 'atom01-yubin-118z' THEN 822
    WHEN 'atom01-yubin-119z' THEN 859
    WHEN 'atom01-yubin-120z' THEN 861
    WHEN 'atom01-yubin-207a' THEN 1028
    WHEN 'atom01-yubin-208a' THEN 973
    WHEN 'atom01-yubin-209a' THEN 1007
    WHEN 'atom01-yubin-210a' THEN 1034
    WHEN 'atom01-yubin-219z' THEN 226
    WHEN 'atom01-yubin-301z' THEN 77
    WHEN 'atom01-yubin-317z' THEN 294
    WHEN 'atom01-yubin-318z' THEN 312
    WHEN 'atom01-yubin-319z' THEN 369
    WHEN 'atom01-yubin-329z' THEN 351
    WHEN 'atom01-yubin-331z' THEN 1116
    WHEN 'atom01-yubin-332z' THEN 969
    WHEN 'atom01-yubin-333z' THEN 1035
    WHEN 'atom01-yubin-336z' THEN 115
    WHEN 'atom01-yubin-338z' THEN 61
    WHEN 'binary01-chaeyeon-101z' THEN 1181
    WHEN 'binary01-chaeyeon-102z' THEN 1204
    WHEN 'binary01-chaeyeon-103z' THEN 1154
    WHEN 'binary01-chaeyeon-104a' THEN 85
    WHEN 'binary01-chaeyeon-104z' THEN 1226
    WHEN 'binary01-chaeyeon-105a' THEN 79
    WHEN 'binary01-chaeyeon-105z' THEN 1214
    WHEN 'binary01-chaeyeon-106z' THEN 1224
    WHEN 'binary01-chaeyeon-107a' THEN 87
    WHEN 'binary01-chaeyeon-107z' THEN 1207
    WHEN 'binary01-chaeyeon-108z' THEN 1191
    WHEN 'binary01-chaeyeon-109z' THEN 923
    WHEN 'binary01-chaeyeon-110z' THEN 891
    WHEN 'binary01-chaeyeon-111z' THEN 948
    WHEN 'binary01-chaeyeon-112z' THEN 924
    WHEN 'binary01-chaeyeon-113z' THEN 1001
    WHEN 'binary01-chaeyeon-114z' THEN 935
    WHEN 'binary01-chaeyeon-115z' THEN 915
    WHEN 'binary01-chaeyeon-116a' THEN 30
    WHEN 'binary01-chaeyeon-116z' THEN 946
    WHEN 'binary01-chaeyeon-117z' THEN 870
    WHEN 'binary01-chaeyeon-118z' THEN 824
    WHEN 'binary01-chaeyeon-119z' THEN 846
    WHEN 'binary01-chaeyeon-120z' THEN 857
    WHEN 'binary01-chaeyeon-201z' THEN 264
    WHEN 'binary01-chaeyeon-205z' THEN 229
    WHEN 'binary01-chaeyeon-206z' THEN 213
    WHEN 'binary01-chaeyeon-207a' THEN 1695
    WHEN 'binary01-chaeyeon-208a' THEN 1689
    WHEN 'binary01-chaeyeon-209a' THEN 219
    WHEN 'binary01-chaeyeon-210a' THEN 2064
    WHEN 'binary01-chaeyeon-211a' THEN 2041
    WHEN 'binary01-chaeyeon-212a' THEN 2116
    WHEN 'binary01-chaeyeon-213a' THEN 2132
    WHEN 'binary01-chaeyeon-310z' THEN 576
    WHEN 'binary01-chaeyeon-323z' THEN 165
    WHEN 'binary01-chaeyeon-325z' THEN 993
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('atom01-chaeyeon-101a', 299),
    ('atom01-chaeyeon-101z', 930),
    ('atom01-chaeyeon-102a', 301),
    ('atom01-chaeyeon-102z', 938),
    ('atom01-chaeyeon-103a', 303),
    ('atom01-chaeyeon-103z', 936),
    ('atom01-chaeyeon-104a', 344),
    ('atom01-chaeyeon-104z', 895),
    ('atom01-chaeyeon-105a', 312),
    ('atom01-chaeyeon-105z', 943),
    ('atom01-chaeyeon-106a', 318),
    ('atom01-chaeyeon-106z', 999),
    ('atom01-chaeyeon-107a', 297),
    ('atom01-chaeyeon-107z', 905),
    ('atom01-chaeyeon-108a', 316),
    ('atom01-chaeyeon-108z', 971),
    ('atom01-chaeyeon-109a', 140),
    ('atom01-chaeyeon-109z', 789),
    ('atom01-chaeyeon-110a', 142),
    ('atom01-chaeyeon-110z', 756),
    ('atom01-chaeyeon-111a', 152),
    ('atom01-chaeyeon-111z', 813),
    ('atom01-chaeyeon-112a', 162),
    ('atom01-chaeyeon-112z', 782),
    ('atom01-chaeyeon-113a', 146),
    ('atom01-chaeyeon-113z', 770),
    ('atom01-chaeyeon-114a', 150),
    ('atom01-chaeyeon-114z', 711),
    ('atom01-chaeyeon-115a', 142),
    ('atom01-chaeyeon-115z', 762),
    ('atom01-chaeyeon-116a', 145),
    ('atom01-chaeyeon-116z', 684),
    ('atom01-chaeyeon-117a', 93),
    ('atom01-chaeyeon-117z', 541),
    ('atom01-chaeyeon-118a', 86),
    ('atom01-chaeyeon-118z', 586),
    ('atom01-chaeyeon-119a', 83),
    ('atom01-chaeyeon-119z', 537),
    ('atom01-chaeyeon-120z', 546),
    ('atom01-chaeyeon-201z', 253),
    ('atom01-chaeyeon-202z', 283),
    ('atom01-chaeyeon-216z', 198),
    ('atom01-chaeyeon-217z', 165),
    ('atom01-chaeyeon-219z', 189),
    ('atom01-chaeyeon-318z', 281),
    ('atom01-chaeyeon-319z', 353),
    ('atom01-chaeyeon-329z', 329),
    ('atom01-chaeyeon-331z', 1075),
    ('atom01-chaeyeon-332z', 915),
    ('atom01-chaeyeon-333z', 984),
    ('atom01-chaeyeon-336z', 117),
    ('atom01-chaeyeon-338z', 49),
    ('atom01-dahyun-101z', 484),
    ('atom01-dahyun-102z', 517),
    ('atom01-dahyun-103a', 28),
    ('atom01-dahyun-103z', 443),
    ('atom01-dahyun-104a', 34),
    ('atom01-dahyun-104z', 466),
    ('atom01-dahyun-105a', 34),
    ('atom01-dahyun-105z', 461),
    ('atom01-dahyun-106z', 504),
    ('atom01-dahyun-107z', 495),
    ('atom01-dahyun-108z', 512),
    ('atom01-dahyun-109z', 425),
    ('atom01-dahyun-110a', 31),
    ('atom01-dahyun-110z', 407),
    ('atom01-dahyun-111a', 30),
    ('atom01-dahyun-111z', 451),
    ('atom01-dahyun-112z', 430),
    ('atom01-dahyun-113a', 29),
    ('atom01-dahyun-113z', 394),
    ('atom01-dahyun-114a', 32),
    ('atom01-dahyun-114z', 418),
    ('atom01-dahyun-115z', 411),
    ('atom01-dahyun-116a', 31),
    ('atom01-dahyun-116z', 398),
    ('atom01-dahyun-117z', 476),
    ('atom01-dahyun-118z', 476),
    ('atom01-dahyun-119z', 521),
    ('atom01-dahyun-120a', 88),
    ('atom01-dahyun-120z', 489),
    ('atom01-dahyun-201z', 147),
    ('atom01-dahyun-216z', 107),
    ('atom01-dahyun-219z', 154),
    ('atom01-dahyun-331z', 1030),
    ('atom01-dahyun-332z', 854),
    ('atom01-dahyun-333z', 936),
    ('atom01-dahyun-336z', 106),
    ('atom01-dahyun-337z', 54),
    ('atom01-hyerin-101a', 354),
    ('atom01-hyerin-101z', 1130),
    ('atom01-hyerin-102a', 345),
    ('atom01-hyerin-102z', 1094),
    ('atom01-hyerin-103a', 367),
    ('atom01-hyerin-103z', 1141),
    ('atom01-hyerin-104a', 359),
    ('atom01-hyerin-104z', 1080),
    ('atom01-hyerin-105a', 356),
    ('atom01-hyerin-105z', 1090),
    ('atom01-hyerin-106a', 348),
    ('atom01-hyerin-106z', 1117),
    ('atom01-hyerin-107a', 340),
    ('atom01-hyerin-107z', 1081),
    ('atom01-hyerin-108a', 349),
    ('atom01-hyerin-108z', 1092),
    ('atom01-hyerin-109a', 187),
    ('atom01-hyerin-109z', 808),
    ('atom01-hyerin-110a', 188),
    ('atom01-hyerin-110z', 781),
    ('atom01-hyerin-111a', 182),
    ('atom01-hyerin-111z', 787),
    ('atom01-hyerin-112a', 180),
    ('atom01-hyerin-112z', 824),
    ('atom01-hyerin-113a', 188),
    ('atom01-hyerin-113z', 761),
    ('atom01-hyerin-114a', 188),
    ('atom01-hyerin-114z', 834),
    ('atom01-hyerin-115a', 173),
    ('atom01-hyerin-115z', 779),
    ('atom01-hyerin-116a', 193),
    ('atom01-hyerin-116z', 817),
    ('atom01-hyerin-117a', 89),
    ('atom01-hyerin-117z', 884),
    ('atom01-hyerin-118a', 79),
    ('atom01-hyerin-118z', 854),
    ('atom01-hyerin-119a', 90),
    ('atom01-hyerin-119z', 858),
    ('atom01-hyerin-120a', 87),
    ('atom01-hyerin-120z', 841),
    ('atom01-hyerin-202z', 329),
    ('atom01-hyerin-207a', 989),
    ('atom01-hyerin-208a', 1007),
    ('atom01-hyerin-210a', 974),
    ('atom01-hyerin-216z', 185),
    ('atom01-hyerin-217z', 187),
    ('atom01-hyerin-303z', 80),
    ('atom01-hyerin-318z', 308),
    ('atom01-hyerin-319z', 334),
    ('atom01-hyerin-329z', 353),
    ('atom01-hyerin-331z', 1015),
    ('atom01-hyerin-332z', 959),
    ('atom01-hyerin-333z', 917),
    ('atom01-hyerin-335z', 95),
    ('atom01-jiwoo-101a', 326),
    ('atom01-jiwoo-101z', 1057),
    ('atom01-jiwoo-102a', 328),
    ('atom01-jiwoo-102z', 1084),
    ('atom01-jiwoo-103a', 302),
    ('atom01-jiwoo-103z', 1065),
    ('atom01-jiwoo-104a', 344),
    ('atom01-jiwoo-104z', 1041),
    ('atom01-jiwoo-105a', 333),
    ('atom01-jiwoo-105z', 1071),
    ('atom01-jiwoo-106a', 348),
    ('atom01-jiwoo-106z', 1075),
    ('atom01-jiwoo-107a', 326),
    ('atom01-jiwoo-107z', 1096),
    ('atom01-jiwoo-108a', 320),
    ('atom01-jiwoo-108z', 1024),
    ('atom01-jiwoo-109a', 167),
    ('atom01-jiwoo-109z', 799),
    ('atom01-jiwoo-110a', 177),
    ('atom01-jiwoo-110z', 810),
    ('atom01-jiwoo-111a', 184),
    ('atom01-jiwoo-111z', 833),
    ('atom01-jiwoo-112a', 172),
    ('atom01-jiwoo-112z', 771),
    ('atom01-jiwoo-113a', 182),
    ('atom01-jiwoo-113z', 813),
    ('atom01-jiwoo-114a', 181),
    ('atom01-jiwoo-114z', 810),
    ('atom01-jiwoo-115a', 170),
    ('atom01-jiwoo-115z', 884),
    ('atom01-jiwoo-116a', 168),
    ('atom01-jiwoo-116z', 745),
    ('atom01-jiwoo-117z', 557),
    ('atom01-jiwoo-118a', 85),
    ('atom01-jiwoo-118z', 554),
    ('atom01-jiwoo-119z', 541),
    ('atom01-jiwoo-120z', 539),
    ('atom01-jiwoo-201z', 293),
    ('atom01-jiwoo-317z', 281),
    ('atom01-jiwoo-318z', 301),
    ('atom01-jiwoo-329z', 334),
    ('atom01-jiwoo-331z', 1056),
    ('atom01-jiwoo-332z', 963),
    ('atom01-jiwoo-333z', 980),
    ('atom01-kaede-101z', 731),
    ('atom01-kaede-102a', 34),
    ('atom01-kaede-102z', 742),
    ('atom01-kaede-103z', 720),
    ('atom01-kaede-104z', 723),
    ('atom01-kaede-105a', 33),
    ('atom01-kaede-105z', 728),
    ('atom01-kaede-106a', 33),
    ('atom01-kaede-106z', 749),
    ('atom01-kaede-107a', 31),
    ('atom01-kaede-107z', 717),
    ('atom01-kaede-108z', 707),
    ('atom01-kaede-109z', 454),
    ('atom01-kaede-110z', 481),
    ('atom01-kaede-111z', 477),
    ('atom01-kaede-112a', 27),
    ('atom01-kaede-112z', 500),
    ('atom01-kaede-113z', 472),
    ('atom01-kaede-114z', 471),
    ('atom01-kaede-115a', 31),
    ('atom01-kaede-115z', 479),
    ('atom01-kaede-116z', 479),
    ('atom01-kaede-117a', 87),
    ('atom01-kaede-117z', 503),
    ('atom01-kaede-118z', 567),
    ('atom01-kaede-119z', 557),
    ('atom01-kaede-120z', 561),
    ('atom01-kaede-317z', 411),
    ('atom01-kaede-318z', 569),
    ('atom01-kaede-319z', 891),
    ('atom01-kaede-329z', 329),
    ('atom01-kaede-331z', 1104),
    ('atom01-kaede-332z', 908),
    ('atom01-kaede-333z', 947),
    ('atom01-kaede-336z', 110),
    ('atom01-kaede-337z', 51),
    ('atom01-nakyoung-101a', 228),
    ('atom01-nakyoung-101z', 886),
    ('atom01-nakyoung-102a', 234),
    ('atom01-nakyoung-102z', 895),
    ('atom01-nakyoung-103a', 233),
    ('atom01-nakyoung-103z', 907),
    ('atom01-nakyoung-104a', 204),
    ('atom01-nakyoung-104z', 925),
    ('atom01-nakyoung-105a', 264),
    ('atom01-nakyoung-105z', 937),
    ('atom01-nakyoung-106a', 224),
    ('atom01-nakyoung-106z', 888),
    ('atom01-nakyoung-107a', 240),
    ('atom01-nakyoung-107z', 982),
    ('atom01-nakyoung-108a', 249),
    ('atom01-nakyoung-108z', 928),
    ('atom01-nakyoung-109a', 181),
    ('atom01-nakyoung-109z', 972),
    ('atom01-nakyoung-110a', 203),
    ('atom01-nakyoung-110z', 945),
    ('atom01-nakyoung-111a', 189),
    ('atom01-nakyoung-111z', 912),
    ('atom01-nakyoung-112a', 198),
    ('atom01-nakyoung-112z', 910),
    ('atom01-nakyoung-113a', 206),
    ('atom01-nakyoung-113z', 993),
    ('atom01-nakyoung-114a', 203),
    ('atom01-nakyoung-114z', 994),
    ('atom01-nakyoung-115a', 213),
    ('atom01-nakyoung-115z', 942),
    ('atom01-nakyoung-116a', 202),
    ('atom01-nakyoung-116z', 935),
    ('atom01-nakyoung-117z', 786),
    ('atom01-nakyoung-118z', 753),
    ('atom01-nakyoung-119z', 753),
    ('atom01-nakyoung-120a', 83),
    ('atom01-nakyoung-120z', 803),
    ('atom01-nakyoung-202a', 21),
    ('atom01-nakyoung-208a', 1028),
    ('atom01-nakyoung-209a', 1044),
    ('atom01-nakyoung-210a', 1014),
    ('atom01-nakyoung-211a', 357),
    ('atom01-nakyoung-216z', 248),
    ('atom01-nakyoung-317z', 277),
    ('atom01-nakyoung-318z', 314),
    ('atom01-nakyoung-319z', 390),
    ('atom01-nakyoung-329z', 350),
    ('atom01-nakyoung-331z', 1102),
    ('atom01-nakyoung-332z', 927),
    ('atom01-nakyoung-333z', 968),
    ('atom01-nakyoung-337z', 51),
    ('atom01-seoyeon-101a', 364),
    ('atom01-seoyeon-101z', 1288),
    ('atom01-seoyeon-102a', 380),
    ('atom01-seoyeon-102z', 1305),
    ('atom01-seoyeon-103a', 345),
    ('atom01-seoyeon-103z', 1360),
    ('atom01-seoyeon-104a', 353),
    ('atom01-seoyeon-104z', 1342),
    ('atom01-seoyeon-105a', 346),
    ('atom01-seoyeon-105z', 1302),
    ('atom01-seoyeon-106a', 365),
    ('atom01-seoyeon-106z', 1403),
    ('atom01-seoyeon-107a', 337),
    ('atom01-seoyeon-107z', 1309),
    ('atom01-seoyeon-108a', 367),
    ('atom01-seoyeon-108z', 1411),
    ('atom01-seoyeon-109a', 172),
    ('atom01-seoyeon-109z', 788),
    ('atom01-seoyeon-110a', 162),
    ('atom01-seoyeon-110z', 765),
    ('atom01-seoyeon-111a', 177),
    ('atom01-seoyeon-111z', 788),
    ('atom01-seoyeon-112a', 175),
    ('atom01-seoyeon-112z', 778),
    ('atom01-seoyeon-113a', 177),
    ('atom01-seoyeon-113z', 799),
    ('atom01-seoyeon-114a', 164),
    ('atom01-seoyeon-114z', 799),
    ('atom01-seoyeon-115a', 185),
    ('atom01-seoyeon-115z', 760),
    ('atom01-seoyeon-116a', 174),
    ('atom01-seoyeon-116z', 794),
    ('atom01-seoyeon-117z', 712),
    ('atom01-seoyeon-118z', 707),
    ('atom01-seoyeon-119z', 659),
    ('atom01-seoyeon-120a', 92),
    ('atom01-seoyeon-120z', 684),
    ('atom01-seoyeon-219z', 241),
    ('atom01-seoyeon-331z', 1068),
    ('atom01-seoyeon-332z', 1015),
    ('atom01-seoyeon-333z', 1041),
    ('atom01-seoyeon-338z', 58),
    ('atom01-soomin-101a', 210),
    ('atom01-soomin-101z', 794),
    ('atom01-soomin-102a', 193),
    ('atom01-soomin-102z', 815),
    ('atom01-soomin-103a', 210),
    ('atom01-soomin-103z', 809),
    ('atom01-soomin-104a', 203),
    ('atom01-soomin-104z', 809),
    ('atom01-soomin-105a', 208),
    ('atom01-soomin-105z', 865),
    ('atom01-soomin-106a', 201),
    ('atom01-soomin-106z', 854),
    ('atom01-soomin-107a', 206),
    ('atom01-soomin-107z', 808),
    ('atom01-soomin-108z', 862),
    ('atom01-soomin-109a', 161),
    ('atom01-soomin-109z', 854),
    ('atom01-soomin-110a', 150),
    ('atom01-soomin-110z', 856),
    ('atom01-soomin-111a', 111),
    ('atom01-soomin-111z', 846),
    ('atom01-soomin-112a', 179),
    ('atom01-soomin-112z', 819),
    ('atom01-soomin-113a', 154),
    ('atom01-soomin-113z', 853),
    ('atom01-soomin-114a', 148),
    ('atom01-soomin-114z', 818),
    ('atom01-soomin-115a', 157),
    ('atom01-soomin-115z', 878),
    ('atom01-soomin-116a', 145),
    ('atom01-soomin-116z', 815),
    ('atom01-soomin-117z', 541),
    ('atom01-soomin-118a', 85),
    ('atom01-soomin-118z', 540),
    ('atom01-soomin-119z', 525),
    ('atom01-soomin-120z', 520),
    ('atom01-soomin-219z', 174),
    ('atom01-soomin-317z', 301),
    ('atom01-soomin-318z', 308),
    ('atom01-soomin-319z', 360),
    ('atom01-soomin-329z', 335),
    ('atom01-soomin-331z', 1098),
    ('atom01-soomin-332z', 937),
    ('atom01-soomin-333z', 943),
    ('atom01-tokyohaus-000z', 159),
    ('atom01-yooyeon-101a', 389),
    ('atom01-yooyeon-101z', 1162),
    ('atom01-yooyeon-102a', 386),
    ('atom01-yooyeon-102z', 1129),
    ('atom01-yooyeon-103a', 402),
    ('atom01-yooyeon-103z', 1111),
    ('atom01-yooyeon-104a', 390),
    ('atom01-yooyeon-104z', 1109),
    ('atom01-yooyeon-105a', 372),
    ('atom01-yooyeon-105z', 1088),
    ('atom01-yooyeon-106a', 402),
    ('atom01-yooyeon-106z', 1072),
    ('atom01-yooyeon-107a', 386),
    ('atom01-yooyeon-107z', 1091),
    ('atom01-yooyeon-108a', 376),
    ('atom01-yooyeon-108z', 1075),
    ('atom01-yooyeon-109a', 205),
    ('atom01-yooyeon-109z', 926),
    ('atom01-yooyeon-110a', 199),
    ('atom01-yooyeon-110z', 949),
    ('atom01-yooyeon-111a', 225),
    ('atom01-yooyeon-111z', 976),
    ('atom01-yooyeon-112a', 218),
    ('atom01-yooyeon-112z', 943),
    ('atom01-yooyeon-113z', 976),
    ('atom01-yooyeon-114a', 207),
    ('atom01-yooyeon-114z', 919),
    ('atom01-yooyeon-115a', 209),
    ('atom01-yooyeon-115z', 960),
    ('atom01-yooyeon-116a', 209),
    ('atom01-yooyeon-116z', 968),
    ('atom01-yooyeon-117z', 1124),
    ('atom01-yooyeon-118z', 1167),
    ('atom01-yooyeon-119z', 1119),
    ('atom01-yooyeon-120a', 88),
    ('atom01-yooyeon-120z', 1123),
    ('atom01-yooyeon-201z', 326),
    ('atom01-yooyeon-207a', 1040),
    ('atom01-yooyeon-208a', 1008),
    ('atom01-yooyeon-209a', 1029),
    ('atom01-yooyeon-210a', 994),
    ('atom01-yooyeon-211a', 368),
    ('atom01-yooyeon-218z', 303),
    ('atom01-yooyeon-219z', 299),
    ('atom01-yooyeon-302z', 29),
    ('atom01-yooyeon-317z', 256),
    ('atom01-yooyeon-318z', 314),
    ('atom01-yooyeon-319z', 376),
    ('atom01-yooyeon-331z', 1138),
    ('atom01-yooyeon-332z', 1046),
    ('atom01-yooyeon-333z', 1004),
    ('atom01-yubin-101a', 241),
    ('atom01-yubin-101z', 786),
    ('atom01-yubin-102a', 296),
    ('atom01-yubin-102z', 767),
    ('atom01-yubin-103a', 260),
    ('atom01-yubin-103z', 751),
    ('atom01-yubin-104a', 278),
    ('atom01-yubin-104z', 788),
    ('atom01-yubin-105a', 273),
    ('atom01-yubin-105z', 770),
    ('atom01-yubin-106a', 258),
    ('atom01-yubin-106z', 805),
    ('atom01-yubin-107a', 240),
    ('atom01-yubin-107z', 809),
    ('atom01-yubin-108a', 258),
    ('atom01-yubin-108z', 742),
    ('atom01-yubin-109a', 215),
    ('atom01-yubin-109z', 1062),
    ('atom01-yubin-110a', 202),
    ('atom01-yubin-110z', 1063),
    ('atom01-yubin-111a', 213),
    ('atom01-yubin-111z', 976),
    ('atom01-yubin-112a', 190),
    ('atom01-yubin-112z', 1031),
    ('atom01-yubin-113a', 208),
    ('atom01-yubin-113z', 1000),
    ('atom01-yubin-114a', 217),
    ('atom01-yubin-114z', 1021),
    ('atom01-yubin-115a', 202),
    ('atom01-yubin-115z', 1003),
    ('atom01-yubin-116a', 224),
    ('atom01-yubin-116z', 1016),
    ('atom01-yubin-117z', 824),
    ('atom01-yubin-118z', 800),
    ('atom01-yubin-119z', 840),
    ('atom01-yubin-120z', 830),
    ('atom01-yubin-207a', 1025),
    ('atom01-yubin-208a', 971),
    ('atom01-yubin-209a', 1004),
    ('atom01-yubin-210a', 1024),
    ('atom01-yubin-219z', 225),
    ('atom01-yubin-301z', 76),
    ('atom01-yubin-317z', 291),
    ('atom01-yubin-318z', 311),
    ('atom01-yubin-319z', 368),
    ('atom01-yubin-329z', 349),
    ('atom01-yubin-331z', 1084),
    ('atom01-yubin-332z', 931),
    ('atom01-yubin-333z', 1008),
    ('atom01-yubin-336z', 114),
    ('atom01-yubin-338z', 60),
    ('binary01-chaeyeon-101z', 1110),
    ('binary01-chaeyeon-102z', 1120),
    ('binary01-chaeyeon-103z', 1057),
    ('binary01-chaeyeon-104a', 84),
    ('binary01-chaeyeon-104z', 1131),
    ('binary01-chaeyeon-105a', 78),
    ('binary01-chaeyeon-105z', 1096),
    ('binary01-chaeyeon-106z', 1126),
    ('binary01-chaeyeon-107a', 86),
    ('binary01-chaeyeon-107z', 1102),
    ('binary01-chaeyeon-108z', 1081),
    ('binary01-chaeyeon-109z', 835),
    ('binary01-chaeyeon-110z', 827),
    ('binary01-chaeyeon-111z', 851),
    ('binary01-chaeyeon-112z', 840),
    ('binary01-chaeyeon-113z', 917),
    ('binary01-chaeyeon-114z', 857),
    ('binary01-chaeyeon-115z', 839),
    ('binary01-chaeyeon-116a', 29),
    ('binary01-chaeyeon-116z', 872),
    ('binary01-chaeyeon-117z', 802),
    ('binary01-chaeyeon-118z', 751),
    ('binary01-chaeyeon-119z', 783),
    ('binary01-chaeyeon-120z', 793),
    ('binary01-chaeyeon-201z', 263),
    ('binary01-chaeyeon-205z', 228),
    ('binary01-chaeyeon-206z', 211),
    ('binary01-chaeyeon-207a', 1687),
    ('binary01-chaeyeon-208a', 1679),
    ('binary01-chaeyeon-209a', 218),
    ('binary01-chaeyeon-210a', 2050),
    ('binary01-chaeyeon-211a', 2033),
    ('binary01-chaeyeon-212a', 2106),
    ('binary01-chaeyeon-213a', 2128),
    ('binary01-chaeyeon-310z', 572),
    ('binary01-chaeyeon-323z', 164),
    ('binary01-chaeyeon-325z', 933)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'binary01-chaeyeon-326z' THEN 982
    WHEN 'binary01-chaeyeon-355z' THEN 609
    WHEN 'binary01-chaeyeon-356z' THEN 459
    WHEN 'binary01-chaeyeon-357z' THEN 576
    WHEN 'binary01-dahyun-101z' THEN 1189
    WHEN 'binary01-dahyun-102z' THEN 1161
    WHEN 'binary01-dahyun-103z' THEN 1202
    WHEN 'binary01-dahyun-104a' THEN 77
    WHEN 'binary01-dahyun-104z' THEN 1196
    WHEN 'binary01-dahyun-105z' THEN 1177
    WHEN 'binary01-dahyun-106z' THEN 1244
    WHEN 'binary01-dahyun-107z' THEN 1210
    WHEN 'binary01-dahyun-108a' THEN 76
    WHEN 'binary01-dahyun-108z' THEN 1188
    WHEN 'binary01-dahyun-109z' THEN 875
    WHEN 'binary01-dahyun-110z' THEN 808
    WHEN 'binary01-dahyun-111z' THEN 918
    WHEN 'binary01-dahyun-112z' THEN 905
    WHEN 'binary01-dahyun-113z' THEN 942
    WHEN 'binary01-dahyun-114z' THEN 919
    WHEN 'binary01-dahyun-115z' THEN 943
    WHEN 'binary01-dahyun-116z' THEN 860
    WHEN 'binary01-dahyun-117z' THEN 821
    WHEN 'binary01-dahyun-118z' THEN 768
    WHEN 'binary01-dahyun-119z' THEN 805
    WHEN 'binary01-dahyun-120z' THEN 795
    WHEN 'binary01-dahyun-204z' THEN 198
    WHEN 'binary01-dahyun-205z' THEN 194
    WHEN 'binary01-dahyun-207a' THEN 1646
    WHEN 'binary01-dahyun-208a' THEN 1724
    WHEN 'binary01-dahyun-209a' THEN 211
    WHEN 'binary01-dahyun-216a' THEN 827
    WHEN 'binary01-dahyun-217a' THEN 1779
    WHEN 'binary01-dahyun-305z' THEN 111
    WHEN 'binary01-dahyun-310z' THEN 555
    WHEN 'binary01-dahyun-349z' THEN 59
    WHEN 'binary01-dahyun-351z' THEN 250
    WHEN 'binary01-dahyun-352a' THEN 204
    WHEN 'binary01-dahyun-355z' THEN 618
    WHEN 'binary01-dahyun-356z' THEN 460
    WHEN 'binary01-dahyun-357z' THEN 551
    WHEN 'binary01-hyerin-101a' THEN 81
    WHEN 'binary01-hyerin-101z' THEN 1247
    WHEN 'binary01-hyerin-102a' THEN 81
    WHEN 'binary01-hyerin-102z' THEN 1159
    WHEN 'binary01-hyerin-103a' THEN 78
    WHEN 'binary01-hyerin-103z' THEN 1193
    WHEN 'binary01-hyerin-104a' THEN 80
    WHEN 'binary01-hyerin-104z' THEN 1203
    WHEN 'binary01-hyerin-105a' THEN 84
    WHEN 'binary01-hyerin-105z' THEN 1171
    WHEN 'binary01-hyerin-106z' THEN 1184
    WHEN 'binary01-hyerin-107a' THEN 82
    WHEN 'binary01-hyerin-107z' THEN 1214
    WHEN 'binary01-hyerin-108a' THEN 82
    WHEN 'binary01-hyerin-108z' THEN 1143
    WHEN 'binary01-hyerin-109z' THEN 892
    WHEN 'binary01-hyerin-110a' THEN 28
    WHEN 'binary01-hyerin-110z' THEN 943
    WHEN 'binary01-hyerin-111a' THEN 26
    WHEN 'binary01-hyerin-111z' THEN 875
    WHEN 'binary01-hyerin-112a' THEN 27
    WHEN 'binary01-hyerin-112z' THEN 919
    WHEN 'binary01-hyerin-113a' THEN 31
    WHEN 'binary01-hyerin-113z' THEN 937
    WHEN 'binary01-hyerin-114a' THEN 24
    WHEN 'binary01-hyerin-114z' THEN 900
    WHEN 'binary01-hyerin-115a' THEN 26
    WHEN 'binary01-hyerin-115z' THEN 922
    WHEN 'binary01-hyerin-116z' THEN 894
    WHEN 'binary01-hyerin-117z' THEN 768
    WHEN 'binary01-hyerin-118z' THEN 751
    WHEN 'binary01-hyerin-119z' THEN 737
    WHEN 'binary01-hyerin-120z' THEN 795
    WHEN 'binary01-hyerin-201z' THEN 236
    WHEN 'binary01-hyerin-202z' THEN 252
    WHEN 'binary01-hyerin-205z' THEN 205
    WHEN 'binary01-hyerin-206z' THEN 188
    WHEN 'binary01-hyerin-207a' THEN 1721
    WHEN 'binary01-hyerin-208a' THEN 1685
    WHEN 'binary01-hyerin-216a' THEN 2059
    WHEN 'binary01-hyerin-217a' THEN 1790
    WHEN 'binary01-hyerin-307z' THEN 120
    WHEN 'binary01-hyerin-308z' THEN 124
    WHEN 'binary01-hyerin-310z' THEN 547
    WHEN 'binary01-hyerin-325z' THEN 861
    WHEN 'binary01-hyerin-326z' THEN 970
    WHEN 'binary01-hyerin-342z' THEN 112
    WHEN 'binary01-hyerin-351z' THEN 229
    WHEN 'binary01-hyerin-352a' THEN 202
    WHEN 'binary01-hyerin-355z' THEN 611
    WHEN 'binary01-hyerin-356z' THEN 487
    WHEN 'binary01-hyerin-357z' THEN 568
    WHEN 'binary01-jiwoo-101z' THEN 1249
    WHEN 'binary01-jiwoo-102z' THEN 1192
    WHEN 'binary01-jiwoo-103a' THEN 82
    WHEN 'binary01-jiwoo-103z' THEN 1184
    WHEN 'binary01-jiwoo-104z' THEN 1124
    WHEN 'binary01-jiwoo-105z' THEN 1158
    WHEN 'binary01-jiwoo-106z' THEN 1220
    WHEN 'binary01-jiwoo-107z' THEN 1163
    WHEN 'binary01-jiwoo-108z' THEN 1222
    WHEN 'binary01-jiwoo-109z' THEN 907
    WHEN 'binary01-jiwoo-110a' THEN 35
    WHEN 'binary01-jiwoo-110z' THEN 892
    WHEN 'binary01-jiwoo-111a' THEN 24
    WHEN 'binary01-jiwoo-111z' THEN 922
    WHEN 'binary01-jiwoo-112a' THEN 35
    WHEN 'binary01-jiwoo-112z' THEN 970
    WHEN 'binary01-jiwoo-113z' THEN 903
    WHEN 'binary01-jiwoo-114z' THEN 868
    WHEN 'binary01-jiwoo-115z' THEN 819
    WHEN 'binary01-jiwoo-116a' THEN 37
    WHEN 'binary01-jiwoo-116z' THEN 907
    WHEN 'binary01-jiwoo-117z' THEN 867
    WHEN 'binary01-jiwoo-118z' THEN 895
    WHEN 'binary01-jiwoo-119z' THEN 879
    WHEN 'binary01-jiwoo-120z' THEN 904
    WHEN 'binary01-jiwoo-201z' THEN 254
    WHEN 'binary01-jiwoo-202z' THEN 271
    WHEN 'binary01-jiwoo-206z' THEN 269
    WHEN 'binary01-jiwoo-207a' THEN 1681
    WHEN 'binary01-jiwoo-208a' THEN 1648
    WHEN 'binary01-jiwoo-210a' THEN 2053
    WHEN 'binary01-jiwoo-211a' THEN 2013
    WHEN 'binary01-jiwoo-212a' THEN 2072
    WHEN 'binary01-jiwoo-213a' THEN 2067
    WHEN 'binary01-jiwoo-310z' THEN 542
    WHEN 'binary01-jiwoo-325z' THEN 1011
    WHEN 'binary01-jiwoo-326z' THEN 1046
    WHEN 'binary01-jiwoo-342z' THEN 112
    WHEN 'binary01-jiwoo-355z' THEN 597
    WHEN 'binary01-jiwoo-356z' THEN 485
    WHEN 'binary01-jiwoo-357z' THEN 568
    WHEN 'binary01-kaede-101z' THEN 1267
    WHEN 'binary01-kaede-102a' THEN 82
    WHEN 'binary01-kaede-102z' THEN 1257
    WHEN 'binary01-kaede-103z' THEN 1248
    WHEN 'binary01-kaede-104a' THEN 70
    WHEN 'binary01-kaede-104z' THEN 1253
    WHEN 'binary01-kaede-105a' THEN 77
    WHEN 'binary01-kaede-105z' THEN 1297
    WHEN 'binary01-kaede-106z' THEN 1257
    WHEN 'binary01-kaede-107z' THEN 1208
    WHEN 'binary01-kaede-108z' THEN 1238
    WHEN 'binary01-kaede-109z' THEN 972
    WHEN 'binary01-kaede-110z' THEN 955
    WHEN 'binary01-kaede-111a' THEN 22
    WHEN 'binary01-kaede-111z' THEN 962
    WHEN 'binary01-kaede-112z' THEN 982
    WHEN 'binary01-kaede-113z' THEN 915
    WHEN 'binary01-kaede-114z' THEN 977
    WHEN 'binary01-kaede-115z' THEN 950
    WHEN 'binary01-kaede-116z' THEN 976
    WHEN 'binary01-kaede-117z' THEN 985
    WHEN 'binary01-kaede-118z' THEN 912
    WHEN 'binary01-kaede-119z' THEN 900
    WHEN 'binary01-kaede-120z' THEN 971
    WHEN 'binary01-kaede-204z' THEN 190
    WHEN 'binary01-kaede-207a' THEN 1673
    WHEN 'binary01-kaede-208a' THEN 1680
    WHEN 'binary01-kaede-209a' THEN 212
    WHEN 'binary01-kaede-216a' THEN 2046
    WHEN 'binary01-kaede-217a' THEN 1732
    WHEN 'binary01-kaede-307z' THEN 122
    WHEN 'binary01-kaede-310z' THEN 543
    WHEN 'binary01-kaede-311z' THEN 71
    WHEN 'binary01-kaede-351z' THEN 259
    WHEN 'binary01-kaede-352a' THEN 206
    WHEN 'binary01-kaede-355z' THEN 582
    WHEN 'binary01-kaede-356z' THEN 492
    WHEN 'binary01-kaede-357z' THEN 565
    WHEN 'binary01-kotone-101z' THEN 1440
    WHEN 'binary01-kotone-102z' THEN 1445
    WHEN 'binary01-kotone-103z' THEN 1445
    WHEN 'binary01-kotone-104z' THEN 1476
    WHEN 'binary01-kotone-105z' THEN 1434
    WHEN 'binary01-kotone-106z' THEN 1420
    WHEN 'binary01-kotone-107z' THEN 1487
    WHEN 'binary01-kotone-108z' THEN 1402
    WHEN 'binary01-kotone-109z' THEN 1060
    WHEN 'binary01-kotone-110z' THEN 1046
    WHEN 'binary01-kotone-111a' THEN 27
    WHEN 'binary01-kotone-111z' THEN 1046
    WHEN 'binary01-kotone-112z' THEN 1095
    WHEN 'binary01-kotone-113a' THEN 27
    WHEN 'binary01-kotone-113z' THEN 1030
    WHEN 'binary01-kotone-114z' THEN 1050
    WHEN 'binary01-kotone-115a' THEN 26
    WHEN 'binary01-kotone-115z' THEN 1041
    WHEN 'binary01-kotone-116z' THEN 1066
    WHEN 'binary01-kotone-117z' THEN 872
    WHEN 'binary01-kotone-118z' THEN 897
    WHEN 'binary01-kotone-119z' THEN 796
    WHEN 'binary01-kotone-120z' THEN 862
    WHEN 'binary01-kotone-201z' THEN 374
    WHEN 'binary01-kotone-204z' THEN 223
    WHEN 'binary01-kotone-205z' THEN 226
    WHEN 'binary01-kotone-310z' THEN 556
    WHEN 'binary01-kotone-355z' THEN 598
    WHEN 'binary01-kotone-356z' THEN 476
    WHEN 'binary01-kotone-357z' THEN 568
    WHEN 'binary01-mayu-101z' THEN 784
    WHEN 'binary01-mayu-102z' THEN 754
    WHEN 'binary01-mayu-103z' THEN 781
    WHEN 'binary01-mayu-104z' THEN 798
    WHEN 'binary01-mayu-105z' THEN 795
    WHEN 'binary01-mayu-106z' THEN 851
    WHEN 'binary01-mayu-107z' THEN 739
    WHEN 'binary01-mayu-108z' THEN 758
    WHEN 'binary01-mayu-109z' THEN 623
    WHEN 'binary01-mayu-110z' THEN 689
    WHEN 'binary01-mayu-111z' THEN 642
    WHEN 'binary01-mayu-112z' THEN 647
    WHEN 'binary01-mayu-113z' THEN 635
    WHEN 'binary01-mayu-114z' THEN 642
    WHEN 'binary01-mayu-115a' THEN 23
    WHEN 'binary01-mayu-115z' THEN 675
    WHEN 'binary01-mayu-116z' THEN 657
    WHEN 'binary01-mayu-117z' THEN 721
    WHEN 'binary01-mayu-118z' THEN 738
    WHEN 'binary01-mayu-119z' THEN 709
    WHEN 'binary01-mayu-120z' THEN 741
    WHEN 'binary01-mayu-202z' THEN 181
    WHEN 'binary01-mayu-204z' THEN 131
    WHEN 'binary01-mayu-206z' THEN 212
    WHEN 'binary01-mayu-355z' THEN 584
    WHEN 'binary01-mayu-356z' THEN 424
    WHEN 'binary01-mayu-357z' THEN 519
    WHEN 'binary01-nakyoung-101z' THEN 1427
    WHEN 'binary01-nakyoung-102a' THEN 75
    WHEN 'binary01-nakyoung-102z' THEN 1365
    WHEN 'binary01-nakyoung-103z' THEN 1429
    WHEN 'binary01-nakyoung-104z' THEN 1381
    WHEN 'binary01-nakyoung-105a' THEN 71
    WHEN 'binary01-nakyoung-105z' THEN 1353
    WHEN 'binary01-nakyoung-106z' THEN 1428
    WHEN 'binary01-nakyoung-107z' THEN 1376
    WHEN 'binary01-nakyoung-108z' THEN 1419
    WHEN 'binary01-nakyoung-109a' THEN 25
    WHEN 'binary01-nakyoung-109z' THEN 900
    WHEN 'binary01-nakyoung-110z' THEN 976
    WHEN 'binary01-nakyoung-111z' THEN 900
    WHEN 'binary01-nakyoung-112z' THEN 982
    WHEN 'binary01-nakyoung-113z' THEN 992
    WHEN 'binary01-nakyoung-114z' THEN 1002
    WHEN 'binary01-nakyoung-115z' THEN 944
    WHEN 'binary01-nakyoung-116z' THEN 952
    WHEN 'binary01-nakyoung-117z' THEN 1099
    WHEN 'binary01-nakyoung-118z' THEN 1049
    WHEN 'binary01-nakyoung-119z' THEN 1093
    WHEN 'binary01-nakyoung-120z' THEN 1100
    WHEN 'binary01-nakyoung-207a' THEN 1673
    WHEN 'binary01-nakyoung-208a' THEN 1673
    WHEN 'binary01-nakyoung-310z' THEN 533
    WHEN 'binary01-nakyoung-325z' THEN 960
    WHEN 'binary01-nakyoung-326z' THEN 990
    WHEN 'binary01-nakyoung-355z' THEN 633
    WHEN 'binary01-nakyoung-356z' THEN 503
    WHEN 'binary01-nakyoung-357z' THEN 551
    WHEN 'binary01-nien-101z' THEN 1121
    WHEN 'binary01-nien-102z' THEN 1126
    WHEN 'binary01-nien-103z' THEN 1054
    WHEN 'binary01-nien-104z' THEN 1098
    WHEN 'binary01-nien-105z' THEN 1051
    WHEN 'binary01-nien-106z' THEN 1175
    WHEN 'binary01-nien-107z' THEN 1169
    WHEN 'binary01-nien-108z' THEN 1091
    WHEN 'binary01-nien-109a' THEN 27
    WHEN 'binary01-nien-109z' THEN 950
    WHEN 'binary01-nien-110z' THEN 977
    WHEN 'binary01-nien-111a' THEN 24
    WHEN 'binary01-nien-111z' THEN 940
    WHEN 'binary01-nien-112z' THEN 934
    WHEN 'binary01-nien-113z' THEN 916
    WHEN 'binary01-nien-114z' THEN 974
    WHEN 'binary01-nien-115z' THEN 940
    WHEN 'binary01-nien-116a' THEN 28
    WHEN 'binary01-nien-116z' THEN 953
    WHEN 'binary01-nien-117z' THEN 856
    WHEN 'binary01-nien-118z' THEN 838
    WHEN 'binary01-nien-119z' THEN 835
    WHEN 'binary01-nien-120z' THEN 830
    WHEN 'binary01-nien-203z' THEN 179
    WHEN 'binary01-nien-204z' THEN 174
    WHEN 'binary01-nien-216a' THEN 1470
    WHEN 'binary01-nien-217a' THEN 1817
    WHEN 'binary01-nien-310z' THEN 555
    WHEN 'binary01-nien-332z' THEN 30
    WHEN 'binary01-nien-348z' THEN 44
    WHEN 'binary01-nien-350z' THEN 72
    WHEN 'binary01-nien-351z' THEN 275
    WHEN 'binary01-nien-355z' THEN 602
    WHEN 'binary01-nien-356z' THEN 474
    WHEN 'binary01-nien-357z' THEN 564
    WHEN 'binary01-seoyeon-101z' THEN 1369
    WHEN 'binary01-seoyeon-102z' THEN 1329
    WHEN 'binary01-seoyeon-103a' THEN 80
    WHEN 'binary01-seoyeon-103z' THEN 1354
    WHEN 'binary01-seoyeon-104z' THEN 1376
    WHEN 'binary01-seoyeon-105z' THEN 1365
    WHEN 'binary01-seoyeon-106z' THEN 1338
    WHEN 'binary01-seoyeon-107z' THEN 1369
    WHEN 'binary01-seoyeon-108z' THEN 1400
    WHEN 'binary01-seoyeon-109z' THEN 1035
    WHEN 'binary01-seoyeon-110z' THEN 1049
    WHEN 'binary01-seoyeon-111z' THEN 1035
    WHEN 'binary01-seoyeon-112z' THEN 1051
    WHEN 'binary01-seoyeon-113z' THEN 1081
    WHEN 'binary01-seoyeon-114z' THEN 1081
    WHEN 'binary01-seoyeon-115z' THEN 1090
    WHEN 'binary01-seoyeon-116z' THEN 1080
    WHEN 'binary01-seoyeon-117z' THEN 1321
    WHEN 'binary01-seoyeon-118z' THEN 1263
    WHEN 'binary01-seoyeon-119z' THEN 1276
    WHEN 'binary01-seoyeon-120z' THEN 1266
    WHEN 'binary01-seoyeon-203z' THEN 231
    WHEN 'binary01-seoyeon-205z' THEN 397
    WHEN 'binary01-seoyeon-207a' THEN 1720
    WHEN 'binary01-seoyeon-208a' THEN 1668
    WHEN 'binary01-seoyeon-210a' THEN 2092
    WHEN 'binary01-seoyeon-211a' THEN 2071
    WHEN 'binary01-seoyeon-212a' THEN 2027
    WHEN 'binary01-seoyeon-213a' THEN 2138
    WHEN 'binary01-seoyeon-216a' THEN 2063
    WHEN 'binary01-seoyeon-217a' THEN 1794
    WHEN 'binary01-seoyeon-310z' THEN 551
    WHEN 'binary01-seoyeon-325z' THEN 1671
    WHEN 'binary01-seoyeon-326z' THEN 1708
    WHEN 'binary01-seoyeon-334z' THEN 20116
    WHEN 'binary01-seoyeon-350z' THEN 73
    WHEN 'binary01-seoyeon-351z' THEN 266
    WHEN 'binary01-seoyeon-352a' THEN 208
    WHEN 'binary01-seoyeon-355z' THEN 600
    WHEN 'binary01-seoyeon-356z' THEN 469
    WHEN 'binary01-sohyun-101z' THEN 1423
    WHEN 'binary01-sohyun-102z' THEN 1468
    WHEN 'binary01-sohyun-103z' THEN 1436
    WHEN 'binary01-sohyun-104z' THEN 1537
    WHEN 'binary01-sohyun-105z' THEN 1498
    WHEN 'binary01-sohyun-106z' THEN 1442
    WHEN 'binary01-sohyun-107z' THEN 1425
    WHEN 'binary01-sohyun-108z' THEN 1482
    WHEN 'binary01-sohyun-109z' THEN 1188
    WHEN 'binary01-sohyun-110z' THEN 1189
    WHEN 'binary01-sohyun-111a' THEN 25
    WHEN 'binary01-sohyun-111z' THEN 1299
    WHEN 'binary01-sohyun-112z' THEN 1142
    WHEN 'binary01-sohyun-113z' THEN 1212
    WHEN 'binary01-sohyun-114a' THEN 26
    WHEN 'binary01-sohyun-114z' THEN 1215
    WHEN 'binary01-sohyun-115z' THEN 1242
    WHEN 'binary01-sohyun-116z' THEN 1178
    WHEN 'binary01-sohyun-117z' THEN 1284
    WHEN 'binary01-sohyun-118z' THEN 1320
    WHEN 'binary01-sohyun-119z' THEN 1367
    WHEN 'binary01-sohyun-120z' THEN 1258
    WHEN 'binary01-sohyun-201z' THEN 385
    WHEN 'binary01-sohyun-206z' THEN 403
    WHEN 'binary01-sohyun-216a' THEN 2104
    WHEN 'binary01-sohyun-217a' THEN 1799
    WHEN 'binary01-sohyun-349z' THEN 59
    WHEN 'binary01-sohyun-351z' THEN 272
    WHEN 'binary01-sohyun-355z' THEN 598
    WHEN 'binary01-sohyun-356z' THEN 472
    WHEN 'binary01-sohyun-357z' THEN 580
    WHEN 'binary01-soomin-101z' THEN 1119
    WHEN 'binary01-soomin-102z' THEN 1156
    WHEN 'binary01-soomin-103z' THEN 1119
    WHEN 'binary01-soomin-104z' THEN 1129
    WHEN 'binary01-soomin-105z' THEN 1153
    WHEN 'binary01-soomin-106z' THEN 1122
    WHEN 'binary01-soomin-107z' THEN 1118
    WHEN 'binary01-soomin-108a' THEN 82
    WHEN 'binary01-soomin-108z' THEN 1159
    WHEN 'binary01-soomin-109a' THEN 34
    WHEN 'binary01-soomin-109z' THEN 905
    WHEN 'binary01-soomin-110z' THEN 921
    WHEN 'binary01-soomin-111z' THEN 937
    WHEN 'binary01-soomin-112a' THEN 44
    WHEN 'binary01-soomin-112z' THEN 894
    WHEN 'binary01-soomin-113z' THEN 944
    WHEN 'binary01-soomin-114z' THEN 926
    WHEN 'binary01-soomin-115a' THEN 24
    WHEN 'binary01-soomin-115z' THEN 940
    WHEN 'binary01-soomin-116z' THEN 941
    WHEN 'binary01-soomin-117z' THEN 766
    WHEN 'binary01-soomin-118z' THEN 733
    WHEN 'binary01-soomin-119z' THEN 745
    WHEN 'binary01-soomin-120z' THEN 736
    WHEN 'binary01-soomin-201z' THEN 223
    WHEN 'binary01-soomin-202z' THEN 218
    WHEN 'binary01-soomin-206z' THEN 181
    WHEN 'binary01-soomin-207a' THEN 1673
    WHEN 'binary01-soomin-208a' THEN 1661
    WHEN 'binary01-soomin-210a' THEN 2046
    WHEN 'binary01-soomin-211a' THEN 2019
    WHEN 'binary01-soomin-212a' THEN 2129
    WHEN 'binary01-soomin-213a' THEN 2015
    WHEN 'binary01-soomin-307z' THEN 115
    WHEN 'binary01-soomin-310z' THEN 553
    WHEN 'binary01-soomin-313z' THEN 12
    WHEN 'binary01-soomin-325z' THEN 779
    WHEN 'binary01-soomin-326z' THEN 805
    WHEN 'binary01-soomin-355z' THEN 632
    WHEN 'binary01-soomin-356z' THEN 490
    WHEN 'binary01-soomin-357z' THEN 563
    WHEN 'binary01-xinyu-101z' THEN 932
    WHEN 'binary01-xinyu-102z' THEN 865
    WHEN 'binary01-xinyu-103z' THEN 922
    WHEN 'binary01-xinyu-104z' THEN 963
    WHEN 'binary01-xinyu-105z' THEN 878
    WHEN 'binary01-xinyu-106z' THEN 908
    WHEN 'binary01-xinyu-107z' THEN 894
    WHEN 'binary01-xinyu-108z' THEN 933
    WHEN 'binary01-xinyu-109z' THEN 858
    WHEN 'binary01-xinyu-110z' THEN 868
    WHEN 'binary01-xinyu-111z' THEN 879
    WHEN 'binary01-xinyu-112z' THEN 808
    WHEN 'binary01-xinyu-113z' THEN 843
    WHEN 'binary01-xinyu-114z' THEN 879
    WHEN 'binary01-xinyu-115z' THEN 858
    WHEN 'binary01-xinyu-116z' THEN 821
    WHEN 'binary01-xinyu-117z' THEN 976
    WHEN 'binary01-xinyu-118z' THEN 986
    WHEN 'binary01-xinyu-119z' THEN 937
    WHEN 'binary01-xinyu-120z' THEN 965
    WHEN 'binary01-xinyu-203z' THEN 221
    WHEN 'binary01-xinyu-204z' THEN 213
    WHEN 'binary01-xinyu-206z' THEN 306
    WHEN 'binary01-xinyu-216a' THEN 2037
    WHEN 'binary01-xinyu-217a' THEN 1775
    WHEN 'binary01-xinyu-350z' THEN 71
    WHEN 'binary01-xinyu-351z' THEN 237
    WHEN 'binary01-xinyu-352a' THEN 201
    WHEN 'binary01-xinyu-355z' THEN 582
    WHEN 'binary01-xinyu-356z' THEN 512
    WHEN 'binary01-xinyu-357z' THEN 568
    WHEN 'binary01-yeonji-101a' THEN 76
    WHEN 'binary01-yeonji-101z' THEN 1173
    WHEN 'binary01-yeonji-102z' THEN 1200
    WHEN 'binary01-yeonji-103z' THEN 1130
    WHEN 'binary01-yeonji-104a' THEN 40
    WHEN 'binary01-yeonji-104z' THEN 1105
    WHEN 'binary01-yeonji-105z' THEN 1179
    WHEN 'binary01-yeonji-106z' THEN 1156
    WHEN 'binary01-yeonji-107z' THEN 1121
    WHEN 'binary01-yeonji-108z' THEN 1139
    WHEN 'binary01-yeonji-109z' THEN 945
    WHEN 'binary01-yeonji-110z' THEN 965
    WHEN 'binary01-yeonji-111z' THEN 891
    WHEN 'binary01-yeonji-112z' THEN 946
    WHEN 'binary01-yeonji-113z' THEN 893
    WHEN 'binary01-yeonji-114z' THEN 937
    WHEN 'binary01-yeonji-115z' THEN 946
    WHEN 'binary01-yeonji-116a' THEN 27
    WHEN 'binary01-yeonji-116z' THEN 952
    WHEN 'binary01-yeonji-117z' THEN 724
    WHEN 'binary01-yeonji-118z' THEN 745
    WHEN 'binary01-yeonji-119z' THEN 784
    WHEN 'binary01-yeonji-120z' THEN 710
    WHEN 'binary01-yeonji-201z' THEN 250
    WHEN 'binary01-yeonji-202z' THEN 217
    WHEN 'binary01-yeonji-204z' THEN 170
    WHEN 'binary01-yeonji-308z' THEN 108
    WHEN 'binary01-yeonji-310z' THEN 565
    WHEN 'binary01-yeonji-355z' THEN 583
    WHEN 'binary01-yeonji-356z' THEN 516
    WHEN 'binary01-yeonji-357z' THEN 561
    WHEN 'binary01-yooyeon-101z' THEN 1597
    WHEN 'binary01-yooyeon-102z' THEN 1712
    WHEN 'binary01-yooyeon-103z' THEN 1694
    WHEN 'binary01-yooyeon-104z' THEN 1647
    WHEN 'binary01-yooyeon-105z' THEN 1666
    WHEN 'binary01-yooyeon-106z' THEN 1675
    WHEN 'binary01-yooyeon-107z' THEN 1656
    WHEN 'binary01-yooyeon-108z' THEN 1700
    WHEN 'binary01-yooyeon-109z' THEN 1098
    WHEN 'binary01-yooyeon-110z' THEN 1069
    WHEN 'binary01-yooyeon-111z' THEN 1077
    WHEN 'binary01-yooyeon-112z' THEN 1063
    WHEN 'binary01-yooyeon-113z' THEN 1159
    WHEN 'binary01-yooyeon-114z' THEN 1088
    WHEN 'binary01-yooyeon-115z' THEN 1149
    WHEN 'binary01-yooyeon-116z' THEN 1112
    WHEN 'binary01-yooyeon-117z' THEN 1314
    WHEN 'binary01-yooyeon-118z' THEN 1281
    WHEN 'binary01-yooyeon-119z' THEN 1324
    WHEN 'binary01-yooyeon-120z' THEN 1310
    WHEN 'binary01-yooyeon-203z' THEN 228
    WHEN 'binary01-yooyeon-205z' THEN 374
    WHEN 'binary01-yooyeon-207a' THEN 1670
    WHEN 'binary01-yooyeon-208a' THEN 1705
    WHEN 'binary01-yooyeon-310z' THEN 544
    WHEN 'binary01-yooyeon-325z' THEN 1542
    WHEN 'binary01-yooyeon-326z' THEN 1606
    WHEN 'binary01-yooyeon-355z' THEN 571
    WHEN 'binary01-yooyeon-356z' THEN 479
    WHEN 'binary01-yooyeon-357z' THEN 564
    WHEN 'binary01-yubin-101z' THEN 1300
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('binary01-chaeyeon-326z', 896),
    ('binary01-chaeyeon-355z', 567),
    ('binary01-chaeyeon-356z', 442),
    ('binary01-chaeyeon-357z', 553),
    ('binary01-dahyun-101z', 1111),
    ('binary01-dahyun-102z', 1072),
    ('binary01-dahyun-103z', 1122),
    ('binary01-dahyun-104a', 76),
    ('binary01-dahyun-104z', 1103),
    ('binary01-dahyun-105z', 1077),
    ('binary01-dahyun-106z', 1133),
    ('binary01-dahyun-107z', 1110),
    ('binary01-dahyun-108a', 75),
    ('binary01-dahyun-108z', 1108),
    ('binary01-dahyun-109z', 805),
    ('binary01-dahyun-110z', 737),
    ('binary01-dahyun-111z', 843),
    ('binary01-dahyun-112z', 820),
    ('binary01-dahyun-113z', 852),
    ('binary01-dahyun-114z', 820),
    ('binary01-dahyun-115z', 858),
    ('binary01-dahyun-116z', 784),
    ('binary01-dahyun-117z', 758),
    ('binary01-dahyun-118z', 706),
    ('binary01-dahyun-119z', 743),
    ('binary01-dahyun-120z', 739),
    ('binary01-dahyun-204z', 196),
    ('binary01-dahyun-205z', 192),
    ('binary01-dahyun-207a', 1639),
    ('binary01-dahyun-208a', 1717),
    ('binary01-dahyun-209a', 210),
    ('binary01-dahyun-216a', 819),
    ('binary01-dahyun-217a', 1766),
    ('binary01-dahyun-305z', 109),
    ('binary01-dahyun-310z', 549),
    ('binary01-dahyun-349z', 57),
    ('binary01-dahyun-351z', 245),
    ('binary01-dahyun-352a', 201),
    ('binary01-dahyun-355z', 590),
    ('binary01-dahyun-356z', 439),
    ('binary01-dahyun-357z', 529),
    ('binary01-hyerin-101a', 80),
    ('binary01-hyerin-101z', 1150),
    ('binary01-hyerin-102a', 79),
    ('binary01-hyerin-102z', 1068),
    ('binary01-hyerin-103a', 77),
    ('binary01-hyerin-103z', 1089),
    ('binary01-hyerin-104a', 79),
    ('binary01-hyerin-104z', 1093),
    ('binary01-hyerin-105a', 81),
    ('binary01-hyerin-105z', 1082),
    ('binary01-hyerin-106z', 1090),
    ('binary01-hyerin-107a', 79),
    ('binary01-hyerin-107z', 1106),
    ('binary01-hyerin-108a', 79),
    ('binary01-hyerin-108z', 1047),
    ('binary01-hyerin-109z', 802),
    ('binary01-hyerin-110a', 27),
    ('binary01-hyerin-110z', 847),
    ('binary01-hyerin-111a', 25),
    ('binary01-hyerin-111z', 787),
    ('binary01-hyerin-112a', 25),
    ('binary01-hyerin-112z', 830),
    ('binary01-hyerin-113a', 28),
    ('binary01-hyerin-113z', 860),
    ('binary01-hyerin-114a', 23),
    ('binary01-hyerin-114z', 805),
    ('binary01-hyerin-115a', 24),
    ('binary01-hyerin-115z', 839),
    ('binary01-hyerin-116z', 805),
    ('binary01-hyerin-117z', 699),
    ('binary01-hyerin-118z', 686),
    ('binary01-hyerin-119z', 687),
    ('binary01-hyerin-120z', 743),
    ('binary01-hyerin-201z', 235),
    ('binary01-hyerin-202z', 251),
    ('binary01-hyerin-205z', 204),
    ('binary01-hyerin-206z', 186),
    ('binary01-hyerin-207a', 1698),
    ('binary01-hyerin-208a', 1668),
    ('binary01-hyerin-216a', 2026),
    ('binary01-hyerin-217a', 1774),
    ('binary01-hyerin-307z', 119),
    ('binary01-hyerin-308z', 123),
    ('binary01-hyerin-310z', 544),
    ('binary01-hyerin-325z', 808),
    ('binary01-hyerin-326z', 913),
    ('binary01-hyerin-342z', 111),
    ('binary01-hyerin-351z', 222),
    ('binary01-hyerin-352a', 201),
    ('binary01-hyerin-355z', 557),
    ('binary01-hyerin-356z', 460),
    ('binary01-hyerin-357z', 533),
    ('binary01-jiwoo-101z', 1150),
    ('binary01-jiwoo-102z', 1099),
    ('binary01-jiwoo-103a', 81),
    ('binary01-jiwoo-103z', 1107),
    ('binary01-jiwoo-104z', 1052),
    ('binary01-jiwoo-105z', 1071),
    ('binary01-jiwoo-106z', 1145),
    ('binary01-jiwoo-107z', 1102),
    ('binary01-jiwoo-108z', 1146),
    ('binary01-jiwoo-109z', 823),
    ('binary01-jiwoo-110a', 34),
    ('binary01-jiwoo-110z', 828),
    ('binary01-jiwoo-111a', 22),
    ('binary01-jiwoo-111z', 847),
    ('binary01-jiwoo-112a', 34),
    ('binary01-jiwoo-112z', 882),
    ('binary01-jiwoo-113z', 828),
    ('binary01-jiwoo-114z', 801),
    ('binary01-jiwoo-115z', 746),
    ('binary01-jiwoo-116a', 36),
    ('binary01-jiwoo-116z', 837),
    ('binary01-jiwoo-117z', 806),
    ('binary01-jiwoo-118z', 851),
    ('binary01-jiwoo-119z', 834),
    ('binary01-jiwoo-120z', 847),
    ('binary01-jiwoo-201z', 252),
    ('binary01-jiwoo-202z', 270),
    ('binary01-jiwoo-206z', 268),
    ('binary01-jiwoo-207a', 1674),
    ('binary01-jiwoo-208a', 1644),
    ('binary01-jiwoo-210a', 2042),
    ('binary01-jiwoo-211a', 2008),
    ('binary01-jiwoo-212a', 2068),
    ('binary01-jiwoo-213a', 2059),
    ('binary01-jiwoo-310z', 538),
    ('binary01-jiwoo-325z', 960),
    ('binary01-jiwoo-326z', 987),
    ('binary01-jiwoo-342z', 110),
    ('binary01-jiwoo-355z', 580),
    ('binary01-jiwoo-356z', 474),
    ('binary01-jiwoo-357z', 555),
    ('binary01-kaede-101z', 1184),
    ('binary01-kaede-102a', 80),
    ('binary01-kaede-102z', 1177),
    ('binary01-kaede-103z', 1170),
    ('binary01-kaede-104a', 69),
    ('binary01-kaede-104z', 1180),
    ('binary01-kaede-105a', 76),
    ('binary01-kaede-105z', 1220),
    ('binary01-kaede-106z', 1169),
    ('binary01-kaede-107z', 1142),
    ('binary01-kaede-108z', 1153),
    ('binary01-kaede-109z', 908),
    ('binary01-kaede-110z', 889),
    ('binary01-kaede-111a', 20),
    ('binary01-kaede-111z', 882),
    ('binary01-kaede-112z', 891),
    ('binary01-kaede-113z', 845),
    ('binary01-kaede-114z', 897),
    ('binary01-kaede-115z', 870),
    ('binary01-kaede-116z', 916),
    ('binary01-kaede-117z', 920),
    ('binary01-kaede-118z', 847),
    ('binary01-kaede-119z', 859),
    ('binary01-kaede-120z', 922),
    ('binary01-kaede-204z', 189),
    ('binary01-kaede-207a', 1672),
    ('binary01-kaede-208a', 1678),
    ('binary01-kaede-209a', 211),
    ('binary01-kaede-216a', 2036),
    ('binary01-kaede-217a', 1721),
    ('binary01-kaede-307z', 121),
    ('binary01-kaede-310z', 539),
    ('binary01-kaede-311z', 70),
    ('binary01-kaede-351z', 253),
    ('binary01-kaede-352a', 205),
    ('binary01-kaede-355z', 556),
    ('binary01-kaede-356z', 477),
    ('binary01-kaede-357z', 551),
    ('binary01-kotone-101z', 1371),
    ('binary01-kotone-102z', 1356),
    ('binary01-kotone-103z', 1363),
    ('binary01-kotone-104z', 1386),
    ('binary01-kotone-105z', 1365),
    ('binary01-kotone-106z', 1337),
    ('binary01-kotone-107z', 1408),
    ('binary01-kotone-108z', 1329),
    ('binary01-kotone-109z', 978),
    ('binary01-kotone-110z', 972),
    ('binary01-kotone-111a', 26),
    ('binary01-kotone-111z', 965),
    ('binary01-kotone-112z', 998),
    ('binary01-kotone-113a', 26),
    ('binary01-kotone-113z', 954),
    ('binary01-kotone-114z', 979),
    ('binary01-kotone-115a', 25),
    ('binary01-kotone-115z', 956),
    ('binary01-kotone-116z', 990),
    ('binary01-kotone-117z', 837),
    ('binary01-kotone-118z', 839),
    ('binary01-kotone-119z', 751),
    ('binary01-kotone-120z', 820),
    ('binary01-kotone-201z', 373),
    ('binary01-kotone-204z', 221),
    ('binary01-kotone-205z', 225),
    ('binary01-kotone-310z', 550),
    ('binary01-kotone-355z', 586),
    ('binary01-kotone-356z', 472),
    ('binary01-kotone-357z', 559),
    ('binary01-mayu-101z', 709),
    ('binary01-mayu-102z', 681),
    ('binary01-mayu-103z', 713),
    ('binary01-mayu-104z', 718),
    ('binary01-mayu-105z', 721),
    ('binary01-mayu-106z', 769),
    ('binary01-mayu-107z', 682),
    ('binary01-mayu-108z', 683),
    ('binary01-mayu-109z', 581),
    ('binary01-mayu-110z', 637),
    ('binary01-mayu-111z', 585),
    ('binary01-mayu-112z', 589),
    ('binary01-mayu-113z', 588),
    ('binary01-mayu-114z', 577),
    ('binary01-mayu-115a', 22),
    ('binary01-mayu-115z', 622),
    ('binary01-mayu-116z', 596),
    ('binary01-mayu-117z', 672),
    ('binary01-mayu-118z', 687),
    ('binary01-mayu-119z', 659),
    ('binary01-mayu-120z', 685),
    ('binary01-mayu-202z', 180),
    ('binary01-mayu-204z', 130),
    ('binary01-mayu-206z', 211),
    ('binary01-mayu-355z', 555),
    ('binary01-mayu-356z', 418),
    ('binary01-mayu-357z', 504),
    ('binary01-nakyoung-101z', 1349),
    ('binary01-nakyoung-102a', 74),
    ('binary01-nakyoung-102z', 1306),
    ('binary01-nakyoung-103z', 1336),
    ('binary01-nakyoung-104z', 1316),
    ('binary01-nakyoung-105a', 70),
    ('binary01-nakyoung-105z', 1286),
    ('binary01-nakyoung-106z', 1359),
    ('binary01-nakyoung-107z', 1298),
    ('binary01-nakyoung-108z', 1339),
    ('binary01-nakyoung-109a', 24),
    ('binary01-nakyoung-109z', 835),
    ('binary01-nakyoung-110z', 916),
    ('binary01-nakyoung-111z', 837),
    ('binary01-nakyoung-112z', 933),
    ('binary01-nakyoung-113z', 931),
    ('binary01-nakyoung-114z', 932),
    ('binary01-nakyoung-115z', 880),
    ('binary01-nakyoung-116z', 892),
    ('binary01-nakyoung-117z', 1050),
    ('binary01-nakyoung-118z', 996),
    ('binary01-nakyoung-119z', 1039),
    ('binary01-nakyoung-120z', 1049),
    ('binary01-nakyoung-207a', 1667),
    ('binary01-nakyoung-208a', 1669),
    ('binary01-nakyoung-310z', 527),
    ('binary01-nakyoung-325z', 923),
    ('binary01-nakyoung-326z', 956),
    ('binary01-nakyoung-355z', 617),
    ('binary01-nakyoung-356z', 495),
    ('binary01-nakyoung-357z', 550),
    ('binary01-nien-101z', 1044),
    ('binary01-nien-102z', 1059),
    ('binary01-nien-103z', 981),
    ('binary01-nien-104z', 1021),
    ('binary01-nien-105z', 979),
    ('binary01-nien-106z', 1091),
    ('binary01-nien-107z', 1090),
    ('binary01-nien-108z', 1019),
    ('binary01-nien-109a', 26),
    ('binary01-nien-109z', 877),
    ('binary01-nien-110z', 900),
    ('binary01-nien-111a', 23),
    ('binary01-nien-111z', 866),
    ('binary01-nien-112z', 856),
    ('binary01-nien-113z', 847),
    ('binary01-nien-114z', 896),
    ('binary01-nien-115z', 839),
    ('binary01-nien-116a', 27),
    ('binary01-nien-116z', 880),
    ('binary01-nien-117z', 799),
    ('binary01-nien-118z', 770),
    ('binary01-nien-119z', 775),
    ('binary01-nien-120z', 758),
    ('binary01-nien-203z', 178),
    ('binary01-nien-204z', 172),
    ('binary01-nien-216a', 1466),
    ('binary01-nien-217a', 1807),
    ('binary01-nien-310z', 548),
    ('binary01-nien-332z', 29),
    ('binary01-nien-348z', 43),
    ('binary01-nien-350z', 71),
    ('binary01-nien-351z', 272),
    ('binary01-nien-355z', 576),
    ('binary01-nien-356z', 465),
    ('binary01-nien-357z', 549),
    ('binary01-seoyeon-101z', 1308),
    ('binary01-seoyeon-102z', 1272),
    ('binary01-seoyeon-103a', 79),
    ('binary01-seoyeon-103z', 1292),
    ('binary01-seoyeon-104z', 1316),
    ('binary01-seoyeon-105z', 1292),
    ('binary01-seoyeon-106z', 1271),
    ('binary01-seoyeon-107z', 1299),
    ('binary01-seoyeon-108z', 1339),
    ('binary01-seoyeon-109z', 980),
    ('binary01-seoyeon-110z', 1001),
    ('binary01-seoyeon-111z', 984),
    ('binary01-seoyeon-112z', 997),
    ('binary01-seoyeon-113z', 1035),
    ('binary01-seoyeon-114z', 1021),
    ('binary01-seoyeon-115z', 1041),
    ('binary01-seoyeon-116z', 1029),
    ('binary01-seoyeon-117z', 1286),
    ('binary01-seoyeon-118z', 1227),
    ('binary01-seoyeon-119z', 1238),
    ('binary01-seoyeon-120z', 1235),
    ('binary01-seoyeon-203z', 230),
    ('binary01-seoyeon-205z', 396),
    ('binary01-seoyeon-207a', 1711),
    ('binary01-seoyeon-208a', 1658),
    ('binary01-seoyeon-210a', 2086),
    ('binary01-seoyeon-211a', 2065),
    ('binary01-seoyeon-212a', 2020),
    ('binary01-seoyeon-213a', 2129),
    ('binary01-seoyeon-216a', 2052),
    ('binary01-seoyeon-217a', 1789),
    ('binary01-seoyeon-310z', 548),
    ('binary01-seoyeon-325z', 1604),
    ('binary01-seoyeon-326z', 1641),
    ('binary01-seoyeon-334z', 18199),
    ('binary01-seoyeon-350z', 72),
    ('binary01-seoyeon-351z', 264),
    ('binary01-seoyeon-352a', 207),
    ('binary01-seoyeon-355z', 593),
    ('binary01-seoyeon-356z', 466),
    ('binary01-sohyun-101z', 1377),
    ('binary01-sohyun-102z', 1420),
    ('binary01-sohyun-103z', 1385),
    ('binary01-sohyun-104z', 1476),
    ('binary01-sohyun-105z', 1440),
    ('binary01-sohyun-106z', 1372),
    ('binary01-sohyun-107z', 1359),
    ('binary01-sohyun-108z', 1421),
    ('binary01-sohyun-109z', 1138),
    ('binary01-sohyun-110z', 1132),
    ('binary01-sohyun-111a', 23),
    ('binary01-sohyun-111z', 1234),
    ('binary01-sohyun-112z', 1099),
    ('binary01-sohyun-113z', 1133),
    ('binary01-sohyun-114a', 25),
    ('binary01-sohyun-114z', 1141),
    ('binary01-sohyun-115z', 1159),
    ('binary01-sohyun-116z', 1118),
    ('binary01-sohyun-117z', 1241),
    ('binary01-sohyun-118z', 1259),
    ('binary01-sohyun-119z', 1301),
    ('binary01-sohyun-120z', 1224),
    ('binary01-sohyun-201z', 384),
    ('binary01-sohyun-206z', 402),
    ('binary01-sohyun-216a', 2095),
    ('binary01-sohyun-217a', 1793),
    ('binary01-sohyun-349z', 58),
    ('binary01-sohyun-351z', 268),
    ('binary01-sohyun-355z', 586),
    ('binary01-sohyun-356z', 468),
    ('binary01-sohyun-357z', 576),
    ('binary01-soomin-101z', 1039),
    ('binary01-soomin-102z', 1055),
    ('binary01-soomin-103z', 1034),
    ('binary01-soomin-104z', 1046),
    ('binary01-soomin-105z', 1074),
    ('binary01-soomin-106z', 1043),
    ('binary01-soomin-107z', 1039),
    ('binary01-soomin-108a', 81),
    ('binary01-soomin-108z', 1083),
    ('binary01-soomin-109a', 31),
    ('binary01-soomin-109z', 833),
    ('binary01-soomin-110z', 832),
    ('binary01-soomin-111z', 851),
    ('binary01-soomin-112a', 43),
    ('binary01-soomin-112z', 812),
    ('binary01-soomin-113z', 882),
    ('binary01-soomin-114z', 865),
    ('binary01-soomin-115a', 23),
    ('binary01-soomin-115z', 868),
    ('binary01-soomin-116z', 863),
    ('binary01-soomin-117z', 710),
    ('binary01-soomin-118z', 685),
    ('binary01-soomin-119z', 686),
    ('binary01-soomin-120z', 681),
    ('binary01-soomin-201z', 222),
    ('binary01-soomin-202z', 217),
    ('binary01-soomin-206z', 180),
    ('binary01-soomin-207a', 1663),
    ('binary01-soomin-208a', 1655),
    ('binary01-soomin-210a', 2036),
    ('binary01-soomin-211a', 2018),
    ('binary01-soomin-212a', 2117),
    ('binary01-soomin-213a', 2007),
    ('binary01-soomin-307z', 114),
    ('binary01-soomin-310z', 550),
    ('binary01-soomin-313z', 11),
    ('binary01-soomin-325z', 751),
    ('binary01-soomin-326z', 776),
    ('binary01-soomin-355z', 597),
    ('binary01-soomin-356z', 478),
    ('binary01-soomin-357z', 546),
    ('binary01-xinyu-101z', 889),
    ('binary01-xinyu-102z', 823),
    ('binary01-xinyu-103z', 869),
    ('binary01-xinyu-104z', 912),
    ('binary01-xinyu-105z', 834),
    ('binary01-xinyu-106z', 849),
    ('binary01-xinyu-107z', 858),
    ('binary01-xinyu-108z', 883),
    ('binary01-xinyu-109z', 809),
    ('binary01-xinyu-110z', 817),
    ('binary01-xinyu-111z', 834),
    ('binary01-xinyu-112z', 766),
    ('binary01-xinyu-113z', 793),
    ('binary01-xinyu-114z', 814),
    ('binary01-xinyu-115z', 806),
    ('binary01-xinyu-116z', 766),
    ('binary01-xinyu-117z', 928),
    ('binary01-xinyu-118z', 940),
    ('binary01-xinyu-119z', 891),
    ('binary01-xinyu-120z', 920),
    ('binary01-xinyu-203z', 220),
    ('binary01-xinyu-204z', 212),
    ('binary01-xinyu-206z', 305),
    ('binary01-xinyu-216a', 2023),
    ('binary01-xinyu-217a', 1767),
    ('binary01-xinyu-350z', 70),
    ('binary01-xinyu-351z', 235),
    ('binary01-xinyu-352a', 197),
    ('binary01-xinyu-355z', 574),
    ('binary01-xinyu-356z', 508),
    ('binary01-xinyu-357z', 564),
    ('binary01-yeonji-101a', 75),
    ('binary01-yeonji-101z', 1073),
    ('binary01-yeonji-102z', 1103),
    ('binary01-yeonji-103z', 1035),
    ('binary01-yeonji-104a', 39),
    ('binary01-yeonji-104z', 1006),
    ('binary01-yeonji-105z', 1074),
    ('binary01-yeonji-106z', 1061),
    ('binary01-yeonji-107z', 1048),
    ('binary01-yeonji-108z', 1052),
    ('binary01-yeonji-109z', 860),
    ('binary01-yeonji-110z', 880),
    ('binary01-yeonji-111z', 806),
    ('binary01-yeonji-112z', 852),
    ('binary01-yeonji-113z', 835),
    ('binary01-yeonji-114z', 869),
    ('binary01-yeonji-115z', 840),
    ('binary01-yeonji-116a', 26),
    ('binary01-yeonji-116z', 866),
    ('binary01-yeonji-117z', 673),
    ('binary01-yeonji-118z', 692),
    ('binary01-yeonji-119z', 728),
    ('binary01-yeonji-120z', 654),
    ('binary01-yeonji-201z', 248),
    ('binary01-yeonji-202z', 216),
    ('binary01-yeonji-204z', 169),
    ('binary01-yeonji-308z', 107),
    ('binary01-yeonji-310z', 559),
    ('binary01-yeonji-355z', 559),
    ('binary01-yeonji-356z', 499),
    ('binary01-yeonji-357z', 545),
    ('binary01-yooyeon-101z', 1526),
    ('binary01-yooyeon-102z', 1659),
    ('binary01-yooyeon-103z', 1631),
    ('binary01-yooyeon-104z', 1579),
    ('binary01-yooyeon-105z', 1612),
    ('binary01-yooyeon-106z', 1633),
    ('binary01-yooyeon-107z', 1594),
    ('binary01-yooyeon-108z', 1628),
    ('binary01-yooyeon-109z', 1042),
    ('binary01-yooyeon-110z', 1018),
    ('binary01-yooyeon-111z', 1023),
    ('binary01-yooyeon-112z', 1017),
    ('binary01-yooyeon-113z', 1107),
    ('binary01-yooyeon-114z', 1039),
    ('binary01-yooyeon-115z', 1108),
    ('binary01-yooyeon-116z', 1070),
    ('binary01-yooyeon-117z', 1276),
    ('binary01-yooyeon-118z', 1234),
    ('binary01-yooyeon-119z', 1279),
    ('binary01-yooyeon-120z', 1265),
    ('binary01-yooyeon-203z', 227),
    ('binary01-yooyeon-205z', 373),
    ('binary01-yooyeon-207a', 1669),
    ('binary01-yooyeon-208a', 1699),
    ('binary01-yooyeon-310z', 541),
    ('binary01-yooyeon-325z', 1494),
    ('binary01-yooyeon-326z', 1552),
    ('binary01-yooyeon-355z', 567),
    ('binary01-yooyeon-356z', 478),
    ('binary01-yooyeon-357z', 561),
    ('binary01-yubin-101z', 1212)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'binary01-yubin-102z' THEN 1350
    WHEN 'binary01-yubin-103z' THEN 1378
    WHEN 'binary01-yubin-104z' THEN 1428
    WHEN 'binary01-yubin-105z' THEN 1404
    WHEN 'binary01-yubin-106z' THEN 1341
    WHEN 'binary01-yubin-107z' THEN 1311
    WHEN 'binary01-yubin-108z' THEN 1389
    WHEN 'binary01-yubin-109a' THEN 27
    WHEN 'binary01-yubin-109z' THEN 1053
    WHEN 'binary01-yubin-110z' THEN 1006
    WHEN 'binary01-yubin-111z' THEN 1031
    WHEN 'binary01-yubin-112z' THEN 1071
    WHEN 'binary01-yubin-113z' THEN 997
    WHEN 'binary01-yubin-114z' THEN 960
    WHEN 'binary01-yubin-115z' THEN 949
    WHEN 'binary01-yubin-116z' THEN 984
    WHEN 'binary01-yubin-117z' THEN 967
    WHEN 'binary01-yubin-118z' THEN 960
    WHEN 'binary01-yubin-119z' THEN 985
    WHEN 'binary01-yubin-120z' THEN 996
    WHEN 'binary01-yubin-201z' THEN 361
    WHEN 'binary01-yubin-202z' THEN 352
    WHEN 'binary01-yubin-205z' THEN 279
    WHEN 'binary01-yubin-206z' THEN 279
    WHEN 'binary01-yubin-207a' THEN 1680
    WHEN 'binary01-yubin-208a' THEN 1654
    WHEN 'binary01-yubin-216a' THEN 2047
    WHEN 'binary01-yubin-217a' THEN 1799
    WHEN 'binary01-yubin-310z' THEN 549
    WHEN 'binary01-yubin-325z' THEN 1088
    WHEN 'binary01-yubin-326z' THEN 1081
    WHEN 'binary01-yubin-351z' THEN 243
    WHEN 'binary01-yubin-352a' THEN 207
    WHEN 'binary01-yubin-355z' THEN 579
    WHEN 'binary01-yubin-356z' THEN 460
    WHEN 'binary01-yubin-357z' THEN 532
    WHEN 'cream01-chaewon-326z' THEN 1064
    WHEN 'cream01-chaewon-327z' THEN 1165
    WHEN 'cream01-chaewon-328z' THEN 2010
    WHEN 'cream01-chaewon-331z' THEN 946
    WHEN 'cream01-chaewon-332z' THEN 946
    WHEN 'cream01-chaeyeon-101z' THEN 3106
    WHEN 'cream01-chaeyeon-102z' THEN 3039
    WHEN 'cream01-chaeyeon-103z' THEN 3057
    WHEN 'cream01-chaeyeon-104z' THEN 3063
    WHEN 'cream01-chaeyeon-105z' THEN 3106
    WHEN 'cream01-chaeyeon-106z' THEN 3071
    WHEN 'cream01-chaeyeon-107z' THEN 3202
    WHEN 'cream01-chaeyeon-108z' THEN 3026
    WHEN 'cream01-chaeyeon-109z' THEN 795
    WHEN 'cream01-chaeyeon-110z' THEN 799
    WHEN 'cream01-chaeyeon-111z' THEN 802
    WHEN 'cream01-chaeyeon-112z' THEN 695
    WHEN 'cream01-chaeyeon-113z' THEN 747
    WHEN 'cream01-chaeyeon-114z' THEN 839
    WHEN 'cream01-chaeyeon-115z' THEN 721
    WHEN 'cream01-chaeyeon-116z' THEN 701
    WHEN 'cream01-chaeyeon-117z' THEN 796
    WHEN 'cream01-chaeyeon-118z' THEN 857
    WHEN 'cream01-chaeyeon-119z' THEN 866
    WHEN 'cream01-chaeyeon-120z' THEN 853
    WHEN 'cream01-chaeyeon-201z' THEN 270
    WHEN 'cream01-chaeyeon-203z' THEN 163
    WHEN 'cream01-chaeyeon-205z' THEN 237
    WHEN 'cream01-chaeyeon-206z' THEN 234
    WHEN 'cream01-chaeyeon-207a' THEN 1559
    WHEN 'cream01-chaeyeon-208a' THEN 1611
    WHEN 'cream01-chaeyeon-304z' THEN 634
    WHEN 'cream01-chaeyeon-305z' THEN 596
    WHEN 'cream01-chaeyeon-310z' THEN 3738
    WHEN 'cream01-chaeyeon-311z' THEN 460
    WHEN 'cream01-chaeyeon-312z' THEN 428
    WHEN 'cream01-chaeyeon-313z' THEN 426
    WHEN 'cream01-chaeyeon-314a' THEN 789
    WHEN 'cream01-chaeyeon-315z' THEN 984
    WHEN 'cream01-chaeyeon-316z' THEN 1023
    WHEN 'cream01-chaeyeon-317z' THEN 871
    WHEN 'cream01-chaeyeon-318z' THEN 130
    WHEN 'cream01-chaeyeon-319z' THEN 342
    WHEN 'cream01-chaeyeon-320z' THEN 994
    WHEN 'cream01-chaeyeon-321z' THEN 952
    WHEN 'cream01-chaeyeon-322z' THEN 652
    WHEN 'cream01-chaeyeon-323z' THEN 667
    WHEN 'cream01-chaeyeon-326z' THEN 1214
    WHEN 'cream01-chaeyeon-327z' THEN 856
    WHEN 'cream01-chaeyeon-330z' THEN 1040
    WHEN 'cream01-chaeyeon-331z' THEN 938
    WHEN 'cream01-chaeyeon-332z' THEN 938
    WHEN 'cream01-dahyun-101z' THEN 2477
    WHEN 'cream01-dahyun-102z' THEN 2410
    WHEN 'cream01-dahyun-103z' THEN 2468
    WHEN 'cream01-dahyun-104z' THEN 2484
    WHEN 'cream01-dahyun-105z' THEN 2462
    WHEN 'cream01-dahyun-106z' THEN 2489
    WHEN 'cream01-dahyun-107z' THEN 2561
    WHEN 'cream01-dahyun-108z' THEN 2438
    WHEN 'cream01-dahyun-109z' THEN 861
    WHEN 'cream01-dahyun-110z' THEN 871
    WHEN 'cream01-dahyun-111z' THEN 849
    WHEN 'cream01-dahyun-112z' THEN 828
    WHEN 'cream01-dahyun-113z' THEN 906
    WHEN 'cream01-dahyun-114z' THEN 867
    WHEN 'cream01-dahyun-115z' THEN 878
    WHEN 'cream01-dahyun-116z' THEN 842
    WHEN 'cream01-dahyun-117z' THEN 859
    WHEN 'cream01-dahyun-118z' THEN 914
    WHEN 'cream01-dahyun-119z' THEN 919
    WHEN 'cream01-dahyun-120z' THEN 867
    WHEN 'cream01-dahyun-203z' THEN 184
    WHEN 'cream01-dahyun-204z' THEN 213
    WHEN 'cream01-dahyun-304z' THEN 655
    WHEN 'cream01-dahyun-305z' THEN 655
    WHEN 'cream01-dahyun-306z' THEN 1120
    WHEN 'cream01-dahyun-307z' THEN 1153
    WHEN 'cream01-dahyun-310z' THEN 3860
    WHEN 'cream01-dahyun-311z' THEN 594
    WHEN 'cream01-dahyun-312z' THEN 647
    WHEN 'cream01-dahyun-313z' THEN 586
    WHEN 'cream01-dahyun-314a' THEN 931
    WHEN 'cream01-dahyun-315z' THEN 968
    WHEN 'cream01-dahyun-316z' THEN 972
    WHEN 'cream01-dahyun-317z' THEN 936
    WHEN 'cream01-dahyun-319z' THEN 343
    WHEN 'cream01-dahyun-320z' THEN 914
    WHEN 'cream01-dahyun-321z' THEN 872
    WHEN 'cream01-dahyun-322z' THEN 698
    WHEN 'cream01-dahyun-323z' THEN 669
    WHEN 'cream01-dahyun-326z' THEN 1220
    WHEN 'cream01-dahyun-327z' THEN 882
    WHEN 'cream01-dahyun-331z' THEN 916
    WHEN 'cream01-dahyun-332z' THEN 916
    WHEN 'cream01-hayeon-101z' THEN 1673
    WHEN 'cream01-hayeon-102z' THEN 1726
    WHEN 'cream01-hayeon-103z' THEN 1576
    WHEN 'cream01-hayeon-104z' THEN 1644
    WHEN 'cream01-hayeon-105z' THEN 1650
    WHEN 'cream01-hayeon-106z' THEN 1707
    WHEN 'cream01-hayeon-107z' THEN 1579
    WHEN 'cream01-hayeon-108z' THEN 1652
    WHEN 'cream01-hayeon-109z' THEN 916
    WHEN 'cream01-hayeon-110z' THEN 880
    WHEN 'cream01-hayeon-111z' THEN 889
    WHEN 'cream01-hayeon-112z' THEN 937
    WHEN 'cream01-hayeon-113z' THEN 907
    WHEN 'cream01-hayeon-114z' THEN 922
    WHEN 'cream01-hayeon-115z' THEN 909
    WHEN 'cream01-hayeon-116z' THEN 938
    WHEN 'cream01-hayeon-117z' THEN 876
    WHEN 'cream01-hayeon-118z' THEN 884
    WHEN 'cream01-hayeon-119z' THEN 903
    WHEN 'cream01-hayeon-120z' THEN 890
    WHEN 'cream01-hayeon-205z' THEN 255
    WHEN 'cream01-hayeon-206z' THEN 269
    WHEN 'cream01-hayeon-311z' THEN 758
    WHEN 'cream01-hayeon-312z' THEN 720
    WHEN 'cream01-hayeon-313z' THEN 790
    WHEN 'cream01-hayeon-322z' THEN 655
    WHEN 'cream01-hayeon-323z' THEN 640
    WHEN 'cream01-hayeon-326z' THEN 1057
    WHEN 'cream01-hayeon-327z' THEN 742
    WHEN 'cream01-hayeon-331z' THEN 894
    WHEN 'cream01-hayeon-332z' THEN 894
    WHEN 'cream01-hyerin-101z' THEN 2272
    WHEN 'cream01-hyerin-102z' THEN 2332
    WHEN 'cream01-hyerin-103z' THEN 2265
    WHEN 'cream01-hyerin-104z' THEN 2303
    WHEN 'cream01-hyerin-105z' THEN 2288
    WHEN 'cream01-hyerin-106z' THEN 2324
    WHEN 'cream01-hyerin-107z' THEN 2380
    WHEN 'cream01-hyerin-108z' THEN 2261
    WHEN 'cream01-hyerin-109z' THEN 816
    WHEN 'cream01-hyerin-110z' THEN 829
    WHEN 'cream01-hyerin-111z' THEN 819
    WHEN 'cream01-hyerin-112z' THEN 867
    WHEN 'cream01-hyerin-113z' THEN 883
    WHEN 'cream01-hyerin-114z' THEN 801
    WHEN 'cream01-hyerin-115z' THEN 784
    WHEN 'cream01-hyerin-116z' THEN 832
    WHEN 'cream01-hyerin-117z' THEN 911
    WHEN 'cream01-hyerin-118z' THEN 891
    WHEN 'cream01-hyerin-119z' THEN 908
    WHEN 'cream01-hyerin-120z' THEN 917
    WHEN 'cream01-hyerin-201z' THEN 225
    WHEN 'cream01-hyerin-206z' THEN 266
    WHEN 'cream01-hyerin-303z' THEN 1630
    WHEN 'cream01-hyerin-304z' THEN 581
    WHEN 'cream01-hyerin-305z' THEN 672
    WHEN 'cream01-hyerin-310z' THEN 3671
    WHEN 'cream01-hyerin-311z' THEN 361
    WHEN 'cream01-hyerin-312z' THEN 386
    WHEN 'cream01-hyerin-313z' THEN 388
    WHEN 'cream01-hyerin-314a' THEN 941
    WHEN 'cream01-hyerin-315z' THEN 918
    WHEN 'cream01-hyerin-318z' THEN 127
    WHEN 'cream01-hyerin-319z' THEN 345
    WHEN 'cream01-hyerin-320z' THEN 944
    WHEN 'cream01-hyerin-321z' THEN 918
    WHEN 'cream01-hyerin-322z' THEN 647
    WHEN 'cream01-hyerin-323z' THEN 647
    WHEN 'cream01-hyerin-326z' THEN 1183
    WHEN 'cream01-hyerin-327z' THEN 895
    WHEN 'cream01-hyerin-329z' THEN 1211
    WHEN 'cream01-hyerin-331z' THEN 972
    WHEN 'cream01-hyerin-332z' THEN 972
    WHEN 'cream01-jiwoo-101z' THEN 4037
    WHEN 'cream01-jiwoo-102z' THEN 4009
    WHEN 'cream01-jiwoo-103z' THEN 3868
    WHEN 'cream01-jiwoo-104z' THEN 3889
    WHEN 'cream01-jiwoo-105z' THEN 3960
    WHEN 'cream01-jiwoo-106z' THEN 4024
    WHEN 'cream01-jiwoo-107z' THEN 3995
    WHEN 'cream01-jiwoo-108z' THEN 3966
    WHEN 'cream01-jiwoo-109z' THEN 832
    WHEN 'cream01-jiwoo-110z' THEN 837
    WHEN 'cream01-jiwoo-111z' THEN 855
    WHEN 'cream01-jiwoo-112z' THEN 845
    WHEN 'cream01-jiwoo-113z' THEN 922
    WHEN 'cream01-jiwoo-114z' THEN 892
    WHEN 'cream01-jiwoo-115z' THEN 876
    WHEN 'cream01-jiwoo-116z' THEN 850
    WHEN 'cream01-jiwoo-117z' THEN 1032
    WHEN 'cream01-jiwoo-118z' THEN 950
    WHEN 'cream01-jiwoo-119z' THEN 873
    WHEN 'cream01-jiwoo-120z' THEN 953
    WHEN 'cream01-jiwoo-206z' THEN 265
    WHEN 'cream01-jiwoo-207a' THEN 1628
    WHEN 'cream01-jiwoo-208a' THEN 1472
    WHEN 'cream01-jiwoo-304z' THEN 624
    WHEN 'cream01-jiwoo-305z' THEN 640
    WHEN 'cream01-jiwoo-308z' THEN 71
    WHEN 'cream01-jiwoo-310z' THEN 3716
    WHEN 'cream01-jiwoo-311z' THEN 551
    WHEN 'cream01-jiwoo-312z' THEN 577
    WHEN 'cream01-jiwoo-313z' THEN 603
    WHEN 'cream01-jiwoo-314a' THEN 801
    WHEN 'cream01-jiwoo-315z' THEN 1033
    WHEN 'cream01-jiwoo-316z' THEN 973
    WHEN 'cream01-jiwoo-317z' THEN 903
    WHEN 'cream01-jiwoo-319z' THEN 341
    WHEN 'cream01-jiwoo-320z' THEN 983
    WHEN 'cream01-jiwoo-321z' THEN 949
    WHEN 'cream01-jiwoo-322z' THEN 649
    WHEN 'cream01-jiwoo-323z' THEN 693
    WHEN 'cream01-jiwoo-326z' THEN 1228
    WHEN 'cream01-jiwoo-327z' THEN 920
    WHEN 'cream01-jiwoo-330z' THEN 1033
    WHEN 'cream01-jiwoo-331z' THEN 938
    WHEN 'cream01-jiwoo-332z' THEN 938
    WHEN 'cream01-jiyeon-326z' THEN 1177
    WHEN 'cream01-jiyeon-327z' THEN 1269
    WHEN 'cream01-jiyeon-328z' THEN 1900
    WHEN 'cream01-jiyeon-331z' THEN 945
    WHEN 'cream01-jiyeon-332z' THEN 947
    WHEN 'cream01-joobin-101z' THEN 1511
    WHEN 'cream01-joobin-102z' THEN 1487
    WHEN 'cream01-joobin-103z' THEN 1426
    WHEN 'cream01-joobin-104z' THEN 1486
    WHEN 'cream01-joobin-105z' THEN 1484
    WHEN 'cream01-joobin-106z' THEN 1503
    WHEN 'cream01-joobin-107z' THEN 1486
    WHEN 'cream01-joobin-108z' THEN 1545
    WHEN 'cream01-joobin-109z' THEN 759
    WHEN 'cream01-joobin-110z' THEN 734
    WHEN 'cream01-joobin-111z' THEN 717
    WHEN 'cream01-joobin-112z' THEN 702
    WHEN 'cream01-joobin-113z' THEN 714
    WHEN 'cream01-joobin-114z' THEN 751
    WHEN 'cream01-joobin-115z' THEN 760
    WHEN 'cream01-joobin-116z' THEN 738
    WHEN 'cream01-joobin-117z' THEN 708
    WHEN 'cream01-joobin-118z' THEN 729
    WHEN 'cream01-joobin-119z' THEN 682
    WHEN 'cream01-joobin-120z' THEN 745
    WHEN 'cream01-joobin-205z' THEN 190
    WHEN 'cream01-joobin-311z' THEN 744
    WHEN 'cream01-joobin-312z' THEN 753
    WHEN 'cream01-joobin-313z' THEN 721
    WHEN 'cream01-joobin-322z' THEN 658
    WHEN 'cream01-joobin-323z' THEN 639
    WHEN 'cream01-joobin-326z' THEN 1027
    WHEN 'cream01-joobin-327z' THEN 785
    WHEN 'cream01-joobin-331z' THEN 896
    WHEN 'cream01-joobin-332z' THEN 896
    WHEN 'cream01-kaede-101z' THEN 2637
    WHEN 'cream01-kaede-102z' THEN 2579
    WHEN 'cream01-kaede-103z' THEN 2591
    WHEN 'cream01-kaede-104z' THEN 2590
    WHEN 'cream01-kaede-105z' THEN 2503
    WHEN 'cream01-kaede-106z' THEN 2604
    WHEN 'cream01-kaede-107z' THEN 2574
    WHEN 'cream01-kaede-108z' THEN 2502
    WHEN 'cream01-kaede-109z' THEN 908
    WHEN 'cream01-kaede-110z' THEN 982
    WHEN 'cream01-kaede-111z' THEN 922
    WHEN 'cream01-kaede-112z' THEN 886
    WHEN 'cream01-kaede-113z' THEN 902
    WHEN 'cream01-kaede-114z' THEN 955
    WHEN 'cream01-kaede-115z' THEN 941
    WHEN 'cream01-kaede-116z' THEN 965
    WHEN 'cream01-kaede-117z' THEN 1004
    WHEN 'cream01-kaede-118z' THEN 1015
    WHEN 'cream01-kaede-119z' THEN 991
    WHEN 'cream01-kaede-120z' THEN 918
    WHEN 'cream01-kaede-201z' THEN 306
    WHEN 'cream01-kaede-205z' THEN 277
    WHEN 'cream01-kaede-304z' THEN 671
    WHEN 'cream01-kaede-305z' THEN 618
    WHEN 'cream01-kaede-306z' THEN 1282
    WHEN 'cream01-kaede-307z' THEN 1238
    WHEN 'cream01-kaede-310z' THEN 3756
    WHEN 'cream01-kaede-311z' THEN 609
    WHEN 'cream01-kaede-312z' THEN 625
    WHEN 'cream01-kaede-313z' THEN 678
    WHEN 'cream01-kaede-314a' THEN 934
    WHEN 'cream01-kaede-315z' THEN 948
    WHEN 'cream01-kaede-316z' THEN 975
    WHEN 'cream01-kaede-317z' THEN 881
    WHEN 'cream01-kaede-318z' THEN 123
    WHEN 'cream01-kaede-319z' THEN 337
    WHEN 'cream01-kaede-320z' THEN 949
    WHEN 'cream01-kaede-321z' THEN 885
    WHEN 'cream01-kaede-322z' THEN 837
    WHEN 'cream01-kaede-323z' THEN 848
    WHEN 'cream01-kaede-326z' THEN 1208
    WHEN 'cream01-kaede-327z' THEN 900
    WHEN 'cream01-kaede-331z' THEN 944
    WHEN 'cream01-kaede-332z' THEN 944
    WHEN 'cream01-kotone-101z' THEN 2768
    WHEN 'cream01-kotone-102z' THEN 2747
    WHEN 'cream01-kotone-103z' THEN 2706
    WHEN 'cream01-kotone-104z' THEN 2768
    WHEN 'cream01-kotone-105z' THEN 2693
    WHEN 'cream01-kotone-106z' THEN 2750
    WHEN 'cream01-kotone-107z' THEN 2689
    WHEN 'cream01-kotone-108z' THEN 2747
    WHEN 'cream01-kotone-109z' THEN 1052
    WHEN 'cream01-kotone-110z' THEN 1093
    WHEN 'cream01-kotone-111z' THEN 1045
    WHEN 'cream01-kotone-112z' THEN 1081
    WHEN 'cream01-kotone-113z' THEN 1072
    WHEN 'cream01-kotone-114z' THEN 1022
    WHEN 'cream01-kotone-115z' THEN 1042
    WHEN 'cream01-kotone-116z' THEN 1041
    WHEN 'cream01-kotone-117z' THEN 1153
    WHEN 'cream01-kotone-118z' THEN 1091
    WHEN 'cream01-kotone-119z' THEN 1081
    WHEN 'cream01-kotone-120z' THEN 1202
    WHEN 'cream01-kotone-201z' THEN 312
    WHEN 'cream01-kotone-202z' THEN 358
    WHEN 'cream01-kotone-207a' THEN 1598
    WHEN 'cream01-kotone-208a' THEN 1562
    WHEN 'cream01-kotone-304z' THEN 653
    WHEN 'cream01-kotone-305z' THEN 622
    WHEN 'cream01-kotone-306z' THEN 1417
    WHEN 'cream01-kotone-307z' THEN 1406
    WHEN 'cream01-kotone-310z' THEN 3902
    WHEN 'cream01-kotone-311z' THEN 736
    WHEN 'cream01-kotone-312z' THEN 766
    WHEN 'cream01-kotone-313z' THEN 729
    WHEN 'cream01-kotone-314a' THEN 805
    WHEN 'cream01-kotone-315z' THEN 1037
    WHEN 'cream01-kotone-318z' THEN 129
    WHEN 'cream01-kotone-319z' THEN 327
    WHEN 'cream01-kotone-322z' THEN 617
    WHEN 'cream01-kotone-323z' THEN 652
    WHEN 'cream01-kotone-326z' THEN 1005
    WHEN 'cream01-kotone-327z' THEN 713
    WHEN 'cream01-kotone-331z' THEN 989
    WHEN 'cream01-kotone-332z' THEN 988
    WHEN 'cream01-lynn-101z' THEN 1722
    WHEN 'cream01-lynn-102z' THEN 1712
    WHEN 'cream01-lynn-103z' THEN 1668
    WHEN 'cream01-lynn-104z' THEN 1755
    WHEN 'cream01-lynn-105z' THEN 1687
    WHEN 'cream01-lynn-106z' THEN 1824
    WHEN 'cream01-lynn-107z' THEN 1798
    WHEN 'cream01-lynn-108z' THEN 1679
    WHEN 'cream01-lynn-109z' THEN 895
    WHEN 'cream01-lynn-110z' THEN 870
    WHEN 'cream01-lynn-111z' THEN 830
    WHEN 'cream01-lynn-112z' THEN 891
    WHEN 'cream01-lynn-113z' THEN 812
    WHEN 'cream01-lynn-114z' THEN 847
    WHEN 'cream01-lynn-115z' THEN 805
    WHEN 'cream01-lynn-116z' THEN 836
    WHEN 'cream01-lynn-117z' THEN 893
    WHEN 'cream01-lynn-118z' THEN 887
    WHEN 'cream01-lynn-119z' THEN 888
    WHEN 'cream01-lynn-120z' THEN 887
    WHEN 'cream01-lynn-202z' THEN 256
    WHEN 'cream01-lynn-203z' THEN 202
    WHEN 'cream01-lynn-311z' THEN 799
    WHEN 'cream01-lynn-312z' THEN 802
    WHEN 'cream01-lynn-313z' THEN 831
    WHEN 'cream01-lynn-322z' THEN 804
    WHEN 'cream01-lynn-323z' THEN 814
    WHEN 'cream01-lynn-326z' THEN 1045
    WHEN 'cream01-lynn-327z' THEN 748
    WHEN 'cream01-lynn-331z' THEN 941
    WHEN 'cream01-lynn-332z' THEN 942
    WHEN 'cream01-mayu-101z' THEN 2505
    WHEN 'cream01-mayu-102z' THEN 2507
    WHEN 'cream01-mayu-103z' THEN 2484
    WHEN 'cream01-mayu-104z' THEN 2510
    WHEN 'cream01-mayu-105z' THEN 2463
    WHEN 'cream01-mayu-106z' THEN 2534
    WHEN 'cream01-mayu-107z' THEN 2623
    WHEN 'cream01-mayu-108z' THEN 2468
    WHEN 'cream01-mayu-109z' THEN 804
    WHEN 'cream01-mayu-110z' THEN 817
    WHEN 'cream01-mayu-111z' THEN 822
    WHEN 'cream01-mayu-112z' THEN 834
    WHEN 'cream01-mayu-113z' THEN 853
    WHEN 'cream01-mayu-114z' THEN 867
    WHEN 'cream01-mayu-115z' THEN 857
    WHEN 'cream01-mayu-116z' THEN 909
    WHEN 'cream01-mayu-117z' THEN 918
    WHEN 'cream01-mayu-118z' THEN 944
    WHEN 'cream01-mayu-119z' THEN 887
    WHEN 'cream01-mayu-120z' THEN 919
    WHEN 'cream01-mayu-202z' THEN 254
    WHEN 'cream01-mayu-204z' THEN 187
    WHEN 'cream01-mayu-206z' THEN 264
    WHEN 'cream01-mayu-207a' THEN 1612
    WHEN 'cream01-mayu-208a' THEN 1450
    WHEN 'cream01-mayu-302z' THEN 41
    WHEN 'cream01-mayu-304z' THEN 639
    WHEN 'cream01-mayu-305z' THEN 619
    WHEN 'cream01-mayu-308z' THEN 66
    WHEN 'cream01-mayu-310z' THEN 3694
    WHEN 'cream01-mayu-311z' THEN 539
    WHEN 'cream01-mayu-312z' THEN 581
    WHEN 'cream01-mayu-313z' THEN 569
    WHEN 'cream01-mayu-314a' THEN 808
    WHEN 'cream01-mayu-315z' THEN 1046
    WHEN 'cream01-mayu-319z' THEN 337
    WHEN 'cream01-mayu-322z' THEN 765
    WHEN 'cream01-mayu-323z' THEN 822
    WHEN 'cream01-mayu-326z' THEN 1078
    WHEN 'cream01-mayu-327z' THEN 763
    WHEN 'cream01-mayu-331z' THEN 1020
    WHEN 'cream01-mayu-332z' THEN 1020
    WHEN 'cream01-nakyoung-101z' THEN 2804
    WHEN 'cream01-nakyoung-102z' THEN 2812
    WHEN 'cream01-nakyoung-103z' THEN 2848
    WHEN 'cream01-nakyoung-104z' THEN 2860
    WHEN 'cream01-nakyoung-105z' THEN 2847
    WHEN 'cream01-nakyoung-106z' THEN 2849
    WHEN 'cream01-nakyoung-107z' THEN 2757
    WHEN 'cream01-nakyoung-108z' THEN 2809
    WHEN 'cream01-nakyoung-109z' THEN 1168
    WHEN 'cream01-nakyoung-110z' THEN 1155
    WHEN 'cream01-nakyoung-111z' THEN 1181
    WHEN 'cream01-nakyoung-112z' THEN 1254
    WHEN 'cream01-nakyoung-113z' THEN 1192
    WHEN 'cream01-nakyoung-114z' THEN 1178
    WHEN 'cream01-nakyoung-115z' THEN 1165
    WHEN 'cream01-nakyoung-116z' THEN 1186
    WHEN 'cream01-nakyoung-117z' THEN 1234
    WHEN 'cream01-nakyoung-118z' THEN 1247
    WHEN 'cream01-nakyoung-119z' THEN 1229
    WHEN 'cream01-nakyoung-120z' THEN 1288
    WHEN 'cream01-nakyoung-204z' THEN 324
    WHEN 'cream01-nakyoung-207a' THEN 1497
    WHEN 'cream01-nakyoung-208a' THEN 1668
    WHEN 'cream01-nakyoung-303z' THEN 1580
    WHEN 'cream01-nakyoung-304z' THEN 662
    WHEN 'cream01-nakyoung-305z' THEN 642
    WHEN 'cream01-nakyoung-310z' THEN 3783
    WHEN 'cream01-nakyoung-311z' THEN 972
    WHEN 'cream01-nakyoung-312z' THEN 916
    WHEN 'cream01-nakyoung-313z' THEN 958
    WHEN 'cream01-nakyoung-314a' THEN 805
    WHEN 'cream01-nakyoung-319z' THEN 338
    WHEN 'cream01-nakyoung-320z' THEN 917
    WHEN 'cream01-nakyoung-321z' THEN 875
    WHEN 'cream01-nakyoung-322z' THEN 623
    WHEN 'cream01-nakyoung-323z' THEN 663
    WHEN 'cream01-nakyoung-326z' THEN 1252
    WHEN 'cream01-nakyoung-327z' THEN 875
    WHEN 'cream01-nakyoung-331z' THEN 928
    WHEN 'cream01-nakyoung-332z' THEN 928
    WHEN 'cream01-nien-101z' THEN 2112
    WHEN 'cream01-nien-102z' THEN 1928
    WHEN 'cream01-nien-103z' THEN 1971
    WHEN 'cream01-nien-104z' THEN 2034
    WHEN 'cream01-nien-105z' THEN 2060
    WHEN 'cream01-nien-106z' THEN 2008
    WHEN 'cream01-nien-107z' THEN 1986
    WHEN 'cream01-nien-108z' THEN 1969
    WHEN 'cream01-nien-109z' THEN 1064
    WHEN 'cream01-nien-110z' THEN 1141
    WHEN 'cream01-nien-111z' THEN 1095
    WHEN 'cream01-nien-112z' THEN 1103
    WHEN 'cream01-nien-113z' THEN 1132
    WHEN 'cream01-nien-114z' THEN 1148
    WHEN 'cream01-nien-115z' THEN 1090
    WHEN 'cream01-nien-116z' THEN 1113
    WHEN 'cream01-nien-117z' THEN 1096
    WHEN 'cream01-nien-118z' THEN 1019
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('binary01-yubin-102z', 1253),
    ('binary01-yubin-103z', 1295),
    ('binary01-yubin-104z', 1332),
    ('binary01-yubin-105z', 1316),
    ('binary01-yubin-106z', 1264),
    ('binary01-yubin-107z', 1233),
    ('binary01-yubin-108z', 1305),
    ('binary01-yubin-109a', 26),
    ('binary01-yubin-109z', 999),
    ('binary01-yubin-110z', 938),
    ('binary01-yubin-111z', 973),
    ('binary01-yubin-112z', 1008),
    ('binary01-yubin-113z', 941),
    ('binary01-yubin-114z', 883),
    ('binary01-yubin-115z', 896),
    ('binary01-yubin-116z', 923),
    ('binary01-yubin-117z', 920),
    ('binary01-yubin-118z', 905),
    ('binary01-yubin-119z', 927),
    ('binary01-yubin-120z', 949),
    ('binary01-yubin-201z', 360),
    ('binary01-yubin-202z', 351),
    ('binary01-yubin-205z', 278),
    ('binary01-yubin-206z', 278),
    ('binary01-yubin-207a', 1673),
    ('binary01-yubin-208a', 1641),
    ('binary01-yubin-216a', 2029),
    ('binary01-yubin-217a', 1787),
    ('binary01-yubin-310z', 544),
    ('binary01-yubin-325z', 1033),
    ('binary01-yubin-326z', 1021),
    ('binary01-yubin-351z', 240),
    ('binary01-yubin-352a', 205),
    ('binary01-yubin-355z', 569),
    ('binary01-yubin-356z', 452),
    ('binary01-yubin-357z', 516),
    ('cream01-chaewon-326z', 1049),
    ('cream01-chaewon-327z', 1143),
    ('cream01-chaewon-328z', 1954),
    ('cream01-chaewon-331z', 926),
    ('cream01-chaewon-332z', 898),
    ('cream01-chaeyeon-101z', 3026),
    ('cream01-chaeyeon-102z', 2950),
    ('cream01-chaeyeon-103z', 2965),
    ('cream01-chaeyeon-104z', 2980),
    ('cream01-chaeyeon-105z', 3004),
    ('cream01-chaeyeon-106z', 2987),
    ('cream01-chaeyeon-107z', 3107),
    ('cream01-chaeyeon-108z', 2929),
    ('cream01-chaeyeon-109z', 719),
    ('cream01-chaeyeon-110z', 717),
    ('cream01-chaeyeon-111z', 716),
    ('cream01-chaeyeon-112z', 638),
    ('cream01-chaeyeon-113z', 669),
    ('cream01-chaeyeon-114z', 749),
    ('cream01-chaeyeon-115z', 664),
    ('cream01-chaeyeon-116z', 643),
    ('cream01-chaeyeon-117z', 730),
    ('cream01-chaeyeon-118z', 795),
    ('cream01-chaeyeon-119z', 804),
    ('cream01-chaeyeon-120z', 792),
    ('cream01-chaeyeon-201z', 269),
    ('cream01-chaeyeon-203z', 161),
    ('cream01-chaeyeon-205z', 236),
    ('cream01-chaeyeon-206z', 233),
    ('cream01-chaeyeon-207a', 1553),
    ('cream01-chaeyeon-208a', 1605),
    ('cream01-chaeyeon-304z', 620),
    ('cream01-chaeyeon-305z', 591),
    ('cream01-chaeyeon-310z', 3443),
    ('cream01-chaeyeon-311z', 457),
    ('cream01-chaeyeon-312z', 425),
    ('cream01-chaeyeon-313z', 425),
    ('cream01-chaeyeon-314a', 773),
    ('cream01-chaeyeon-315z', 971),
    ('cream01-chaeyeon-316z', 985),
    ('cream01-chaeyeon-317z', 853),
    ('cream01-chaeyeon-318z', 129),
    ('cream01-chaeyeon-319z', 339),
    ('cream01-chaeyeon-320z', 960),
    ('cream01-chaeyeon-321z', 921),
    ('cream01-chaeyeon-322z', 626),
    ('cream01-chaeyeon-323z', 655),
    ('cream01-chaeyeon-326z', 1143),
    ('cream01-chaeyeon-327z', 817),
    ('cream01-chaeyeon-330z', 1006),
    ('cream01-chaeyeon-331z', 874),
    ('cream01-chaeyeon-332z', 854),
    ('cream01-dahyun-101z', 2388),
    ('cream01-dahyun-102z', 2335),
    ('cream01-dahyun-103z', 2390),
    ('cream01-dahyun-104z', 2397),
    ('cream01-dahyun-105z', 2382),
    ('cream01-dahyun-106z', 2404),
    ('cream01-dahyun-107z', 2461),
    ('cream01-dahyun-108z', 2356),
    ('cream01-dahyun-109z', 803),
    ('cream01-dahyun-110z', 798),
    ('cream01-dahyun-111z', 767),
    ('cream01-dahyun-112z', 758),
    ('cream01-dahyun-113z', 825),
    ('cream01-dahyun-114z', 797),
    ('cream01-dahyun-115z', 818),
    ('cream01-dahyun-116z', 776),
    ('cream01-dahyun-117z', 784),
    ('cream01-dahyun-118z', 836),
    ('cream01-dahyun-119z', 841),
    ('cream01-dahyun-120z', 793),
    ('cream01-dahyun-203z', 183),
    ('cream01-dahyun-204z', 212),
    ('cream01-dahyun-304z', 632),
    ('cream01-dahyun-305z', 641),
    ('cream01-dahyun-306z', 1089),
    ('cream01-dahyun-307z', 1120),
    ('cream01-dahyun-310z', 3532),
    ('cream01-dahyun-311z', 583),
    ('cream01-dahyun-312z', 635),
    ('cream01-dahyun-313z', 581),
    ('cream01-dahyun-314a', 917),
    ('cream01-dahyun-315z', 955),
    ('cream01-dahyun-316z', 941),
    ('cream01-dahyun-317z', 912),
    ('cream01-dahyun-319z', 341),
    ('cream01-dahyun-320z', 880),
    ('cream01-dahyun-321z', 835),
    ('cream01-dahyun-322z', 676),
    ('cream01-dahyun-323z', 649),
    ('cream01-dahyun-326z', 1167),
    ('cream01-dahyun-327z', 846),
    ('cream01-dahyun-331z', 881),
    ('cream01-dahyun-332z', 872),
    ('cream01-hayeon-101z', 1616),
    ('cream01-hayeon-102z', 1647),
    ('cream01-hayeon-103z', 1500),
    ('cream01-hayeon-104z', 1570),
    ('cream01-hayeon-105z', 1575),
    ('cream01-hayeon-106z', 1631),
    ('cream01-hayeon-107z', 1520),
    ('cream01-hayeon-108z', 1574),
    ('cream01-hayeon-109z', 870),
    ('cream01-hayeon-110z', 815),
    ('cream01-hayeon-111z', 825),
    ('cream01-hayeon-112z', 868),
    ('cream01-hayeon-113z', 843),
    ('cream01-hayeon-114z', 858),
    ('cream01-hayeon-115z', 836),
    ('cream01-hayeon-116z', 867),
    ('cream01-hayeon-117z', 824),
    ('cream01-hayeon-118z', 824),
    ('cream01-hayeon-119z', 828),
    ('cream01-hayeon-120z', 826),
    ('cream01-hayeon-205z', 252),
    ('cream01-hayeon-206z', 268),
    ('cream01-hayeon-311z', 750),
    ('cream01-hayeon-312z', 711),
    ('cream01-hayeon-313z', 782),
    ('cream01-hayeon-322z', 640),
    ('cream01-hayeon-323z', 623),
    ('cream01-hayeon-326z', 1040),
    ('cream01-hayeon-327z', 734),
    ('cream01-hayeon-331z', 860),
    ('cream01-hayeon-332z', 844),
    ('cream01-hyerin-101z', 2184),
    ('cream01-hyerin-102z', 2219),
    ('cream01-hyerin-103z', 2192),
    ('cream01-hyerin-104z', 2216),
    ('cream01-hyerin-105z', 2181),
    ('cream01-hyerin-106z', 2233),
    ('cream01-hyerin-107z', 2275),
    ('cream01-hyerin-108z', 2179),
    ('cream01-hyerin-109z', 732),
    ('cream01-hyerin-110z', 762),
    ('cream01-hyerin-111z', 750),
    ('cream01-hyerin-112z', 798),
    ('cream01-hyerin-113z', 804),
    ('cream01-hyerin-114z', 719),
    ('cream01-hyerin-115z', 729),
    ('cream01-hyerin-116z', 759),
    ('cream01-hyerin-117z', 837),
    ('cream01-hyerin-118z', 817),
    ('cream01-hyerin-119z', 827),
    ('cream01-hyerin-120z', 851),
    ('cream01-hyerin-201z', 223),
    ('cream01-hyerin-206z', 265),
    ('cream01-hyerin-303z', 1541),
    ('cream01-hyerin-304z', 562),
    ('cream01-hyerin-305z', 637),
    ('cream01-hyerin-310z', 3340),
    ('cream01-hyerin-311z', 359),
    ('cream01-hyerin-312z', 382),
    ('cream01-hyerin-313z', 384),
    ('cream01-hyerin-314a', 922),
    ('cream01-hyerin-315z', 907),
    ('cream01-hyerin-318z', 125),
    ('cream01-hyerin-319z', 338),
    ('cream01-hyerin-320z', 889),
    ('cream01-hyerin-321z', 881),
    ('cream01-hyerin-322z', 622),
    ('cream01-hyerin-323z', 618),
    ('cream01-hyerin-326z', 1111),
    ('cream01-hyerin-327z', 850),
    ('cream01-hyerin-329z', 1165),
    ('cream01-hyerin-331z', 913),
    ('cream01-hyerin-332z', 899),
    ('cream01-jiwoo-101z', 3963),
    ('cream01-jiwoo-102z', 3924),
    ('cream01-jiwoo-103z', 3789),
    ('cream01-jiwoo-104z', 3794),
    ('cream01-jiwoo-105z', 3871),
    ('cream01-jiwoo-106z', 3946),
    ('cream01-jiwoo-107z', 3882),
    ('cream01-jiwoo-108z', 3882),
    ('cream01-jiwoo-109z', 758),
    ('cream01-jiwoo-110z', 774),
    ('cream01-jiwoo-111z', 776),
    ('cream01-jiwoo-112z', 783),
    ('cream01-jiwoo-113z', 847),
    ('cream01-jiwoo-114z', 848),
    ('cream01-jiwoo-115z', 811),
    ('cream01-jiwoo-116z', 780),
    ('cream01-jiwoo-117z', 959),
    ('cream01-jiwoo-118z', 877),
    ('cream01-jiwoo-119z', 819),
    ('cream01-jiwoo-120z', 898),
    ('cream01-jiwoo-206z', 263),
    ('cream01-jiwoo-207a', 1622),
    ('cream01-jiwoo-208a', 1462),
    ('cream01-jiwoo-304z', 611),
    ('cream01-jiwoo-305z', 631),
    ('cream01-jiwoo-308z', 70),
    ('cream01-jiwoo-310z', 3419),
    ('cream01-jiwoo-311z', 544),
    ('cream01-jiwoo-312z', 569),
    ('cream01-jiwoo-313z', 595),
    ('cream01-jiwoo-314a', 789),
    ('cream01-jiwoo-315z', 1019),
    ('cream01-jiwoo-316z', 949),
    ('cream01-jiwoo-317z', 880),
    ('cream01-jiwoo-319z', 338),
    ('cream01-jiwoo-320z', 948),
    ('cream01-jiwoo-321z', 929),
    ('cream01-jiwoo-322z', 642),
    ('cream01-jiwoo-323z', 673),
    ('cream01-jiwoo-326z', 1194),
    ('cream01-jiwoo-327z', 903),
    ('cream01-jiwoo-330z', 1004),
    ('cream01-jiwoo-331z', 909),
    ('cream01-jiwoo-332z', 910),
    ('cream01-jiyeon-326z', 1129),
    ('cream01-jiyeon-327z', 1226),
    ('cream01-jiyeon-328z', 1865),
    ('cream01-jiyeon-331z', 919),
    ('cream01-jiyeon-332z', 901),
    ('cream01-joobin-101z', 1422),
    ('cream01-joobin-102z', 1412),
    ('cream01-joobin-103z', 1354),
    ('cream01-joobin-104z', 1412),
    ('cream01-joobin-105z', 1407),
    ('cream01-joobin-106z', 1408),
    ('cream01-joobin-107z', 1425),
    ('cream01-joobin-108z', 1449),
    ('cream01-joobin-109z', 685),
    ('cream01-joobin-110z', 664),
    ('cream01-joobin-111z', 652),
    ('cream01-joobin-112z', 639),
    ('cream01-joobin-113z', 650),
    ('cream01-joobin-114z', 698),
    ('cream01-joobin-115z', 688),
    ('cream01-joobin-116z', 670),
    ('cream01-joobin-117z', 640),
    ('cream01-joobin-118z', 659),
    ('cream01-joobin-119z', 612),
    ('cream01-joobin-120z', 661),
    ('cream01-joobin-205z', 189),
    ('cream01-joobin-311z', 730),
    ('cream01-joobin-312z', 733),
    ('cream01-joobin-313z', 709),
    ('cream01-joobin-322z', 632),
    ('cream01-joobin-323z', 612),
    ('cream01-joobin-326z', 977),
    ('cream01-joobin-327z', 751),
    ('cream01-joobin-331z', 837),
    ('cream01-joobin-332z', 823),
    ('cream01-kaede-101z', 2554),
    ('cream01-kaede-102z', 2506),
    ('cream01-kaede-103z', 2520),
    ('cream01-kaede-104z', 2521),
    ('cream01-kaede-105z', 2418),
    ('cream01-kaede-106z', 2514),
    ('cream01-kaede-107z', 2497),
    ('cream01-kaede-108z', 2419),
    ('cream01-kaede-109z', 842),
    ('cream01-kaede-110z', 931),
    ('cream01-kaede-111z', 853),
    ('cream01-kaede-112z', 818),
    ('cream01-kaede-113z', 825),
    ('cream01-kaede-114z', 875),
    ('cream01-kaede-115z', 866),
    ('cream01-kaede-116z', 892),
    ('cream01-kaede-117z', 930),
    ('cream01-kaede-118z', 948),
    ('cream01-kaede-119z', 938),
    ('cream01-kaede-120z', 852),
    ('cream01-kaede-201z', 305),
    ('cream01-kaede-205z', 276),
    ('cream01-kaede-304z', 654),
    ('cream01-kaede-305z', 606),
    ('cream01-kaede-306z', 1259),
    ('cream01-kaede-307z', 1192),
    ('cream01-kaede-310z', 3483),
    ('cream01-kaede-311z', 601),
    ('cream01-kaede-312z', 607),
    ('cream01-kaede-313z', 669),
    ('cream01-kaede-314a', 924),
    ('cream01-kaede-315z', 943),
    ('cream01-kaede-316z', 952),
    ('cream01-kaede-317z', 855),
    ('cream01-kaede-318z', 122),
    ('cream01-kaede-319z', 335),
    ('cream01-kaede-320z', 934),
    ('cream01-kaede-321z', 876),
    ('cream01-kaede-322z', 796),
    ('cream01-kaede-323z', 815),
    ('cream01-kaede-326z', 1163),
    ('cream01-kaede-327z', 880),
    ('cream01-kaede-331z', 900),
    ('cream01-kaede-332z', 879),
    ('cream01-kotone-101z', 2705),
    ('cream01-kotone-102z', 2665),
    ('cream01-kotone-103z', 2642),
    ('cream01-kotone-104z', 2690),
    ('cream01-kotone-105z', 2614),
    ('cream01-kotone-106z', 2664),
    ('cream01-kotone-107z', 2603),
    ('cream01-kotone-108z', 2662),
    ('cream01-kotone-109z', 1001),
    ('cream01-kotone-110z', 1029),
    ('cream01-kotone-111z', 968),
    ('cream01-kotone-112z', 1016),
    ('cream01-kotone-113z', 1009),
    ('cream01-kotone-114z', 961),
    ('cream01-kotone-115z', 984),
    ('cream01-kotone-116z', 977),
    ('cream01-kotone-117z', 1101),
    ('cream01-kotone-118z', 1038),
    ('cream01-kotone-119z', 1026),
    ('cream01-kotone-120z', 1136),
    ('cream01-kotone-201z', 310),
    ('cream01-kotone-202z', 356),
    ('cream01-kotone-207a', 1590),
    ('cream01-kotone-208a', 1558),
    ('cream01-kotone-304z', 636),
    ('cream01-kotone-305z', 613),
    ('cream01-kotone-306z', 1387),
    ('cream01-kotone-307z', 1364),
    ('cream01-kotone-310z', 3673),
    ('cream01-kotone-311z', 729),
    ('cream01-kotone-312z', 760),
    ('cream01-kotone-313z', 715),
    ('cream01-kotone-314a', 799),
    ('cream01-kotone-315z', 1031),
    ('cream01-kotone-318z', 128),
    ('cream01-kotone-319z', 325),
    ('cream01-kotone-322z', 609),
    ('cream01-kotone-323z', 648),
    ('cream01-kotone-326z', 988),
    ('cream01-kotone-327z', 703),
    ('cream01-kotone-331z', 972),
    ('cream01-kotone-332z', 939),
    ('cream01-lynn-101z', 1648),
    ('cream01-lynn-102z', 1641),
    ('cream01-lynn-103z', 1598),
    ('cream01-lynn-104z', 1688),
    ('cream01-lynn-105z', 1625),
    ('cream01-lynn-106z', 1745),
    ('cream01-lynn-107z', 1699),
    ('cream01-lynn-108z', 1602),
    ('cream01-lynn-109z', 828),
    ('cream01-lynn-110z', 785),
    ('cream01-lynn-111z', 762),
    ('cream01-lynn-112z', 809),
    ('cream01-lynn-113z', 756),
    ('cream01-lynn-114z', 764),
    ('cream01-lynn-115z', 742),
    ('cream01-lynn-116z', 763),
    ('cream01-lynn-117z', 817),
    ('cream01-lynn-118z', 813),
    ('cream01-lynn-119z', 820),
    ('cream01-lynn-120z', 830),
    ('cream01-lynn-202z', 255),
    ('cream01-lynn-203z', 201),
    ('cream01-lynn-311z', 789),
    ('cream01-lynn-312z', 783),
    ('cream01-lynn-313z', 818),
    ('cream01-lynn-322z', 756),
    ('cream01-lynn-323z', 782),
    ('cream01-lynn-326z', 1024),
    ('cream01-lynn-327z', 728),
    ('cream01-lynn-331z', 895),
    ('cream01-lynn-332z', 873),
    ('cream01-mayu-101z', 2430),
    ('cream01-mayu-102z', 2410),
    ('cream01-mayu-103z', 2407),
    ('cream01-mayu-104z', 2419),
    ('cream01-mayu-105z', 2393),
    ('cream01-mayu-106z', 2443),
    ('cream01-mayu-107z', 2542),
    ('cream01-mayu-108z', 2389),
    ('cream01-mayu-109z', 747),
    ('cream01-mayu-110z', 748),
    ('cream01-mayu-111z', 756),
    ('cream01-mayu-112z', 767),
    ('cream01-mayu-113z', 790),
    ('cream01-mayu-114z', 807),
    ('cream01-mayu-115z', 791),
    ('cream01-mayu-116z', 832),
    ('cream01-mayu-117z', 857),
    ('cream01-mayu-118z', 877),
    ('cream01-mayu-119z', 810),
    ('cream01-mayu-120z', 859),
    ('cream01-mayu-202z', 253),
    ('cream01-mayu-204z', 186),
    ('cream01-mayu-206z', 263),
    ('cream01-mayu-207a', 1599),
    ('cream01-mayu-208a', 1443),
    ('cream01-mayu-302z', 40),
    ('cream01-mayu-304z', 625),
    ('cream01-mayu-305z', 606),
    ('cream01-mayu-308z', 64),
    ('cream01-mayu-310z', 3414),
    ('cream01-mayu-311z', 534),
    ('cream01-mayu-312z', 573),
    ('cream01-mayu-313z', 560),
    ('cream01-mayu-314a', 802),
    ('cream01-mayu-315z', 1035),
    ('cream01-mayu-319z', 334),
    ('cream01-mayu-322z', 736),
    ('cream01-mayu-323z', 796),
    ('cream01-mayu-326z', 1035),
    ('cream01-mayu-327z', 738),
    ('cream01-mayu-331z', 977),
    ('cream01-mayu-332z', 955),
    ('cream01-nakyoung-101z', 2732),
    ('cream01-nakyoung-102z', 2759),
    ('cream01-nakyoung-103z', 2775),
    ('cream01-nakyoung-104z', 2791),
    ('cream01-nakyoung-105z', 2787),
    ('cream01-nakyoung-106z', 2779),
    ('cream01-nakyoung-107z', 2694),
    ('cream01-nakyoung-108z', 2732),
    ('cream01-nakyoung-109z', 1104),
    ('cream01-nakyoung-110z', 1098),
    ('cream01-nakyoung-111z', 1129),
    ('cream01-nakyoung-112z', 1203),
    ('cream01-nakyoung-113z', 1136),
    ('cream01-nakyoung-114z', 1125),
    ('cream01-nakyoung-115z', 1100),
    ('cream01-nakyoung-116z', 1127),
    ('cream01-nakyoung-117z', 1173),
    ('cream01-nakyoung-118z', 1188),
    ('cream01-nakyoung-119z', 1164),
    ('cream01-nakyoung-120z', 1229),
    ('cream01-nakyoung-204z', 322),
    ('cream01-nakyoung-207a', 1493),
    ('cream01-nakyoung-208a', 1663),
    ('cream01-nakyoung-303z', 1549),
    ('cream01-nakyoung-304z', 644),
    ('cream01-nakyoung-305z', 640),
    ('cream01-nakyoung-310z', 3609),
    ('cream01-nakyoung-311z', 962),
    ('cream01-nakyoung-312z', 903),
    ('cream01-nakyoung-313z', 952),
    ('cream01-nakyoung-314a', 799),
    ('cream01-nakyoung-319z', 337),
    ('cream01-nakyoung-320z', 910),
    ('cream01-nakyoung-321z', 866),
    ('cream01-nakyoung-322z', 617),
    ('cream01-nakyoung-323z', 658),
    ('cream01-nakyoung-326z', 1231),
    ('cream01-nakyoung-327z', 868),
    ('cream01-nakyoung-331z', 914),
    ('cream01-nakyoung-332z', 892),
    ('cream01-nien-101z', 2038),
    ('cream01-nien-102z', 1847),
    ('cream01-nien-103z', 1906),
    ('cream01-nien-104z', 1954),
    ('cream01-nien-105z', 1980),
    ('cream01-nien-106z', 1941),
    ('cream01-nien-107z', 1919),
    ('cream01-nien-108z', 1893),
    ('cream01-nien-109z', 997),
    ('cream01-nien-110z', 1053),
    ('cream01-nien-111z', 1029),
    ('cream01-nien-112z', 1024),
    ('cream01-nien-113z', 1059),
    ('cream01-nien-114z', 1069),
    ('cream01-nien-115z', 1017),
    ('cream01-nien-116z', 1037),
    ('cream01-nien-117z', 1022),
    ('cream01-nien-118z', 972)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'cream01-nien-119z' THEN 1021
    WHEN 'cream01-nien-120z' THEN 1097
    WHEN 'cream01-nien-304z' THEN 699
    WHEN 'cream01-nien-305z' THEN 624
    WHEN 'cream01-nien-306z' THEN 1226
    WHEN 'cream01-nien-307z' THEN 1236
    WHEN 'cream01-nien-310z' THEN 3553
    WHEN 'cream01-nien-311z' THEN 551
    WHEN 'cream01-nien-312z' THEN 587
    WHEN 'cream01-nien-313z' THEN 572
    WHEN 'cream01-nien-314a' THEN 937
    WHEN 'cream01-nien-315z' THEN 1008
    WHEN 'cream01-nien-316z' THEN 981
    WHEN 'cream01-nien-317z' THEN 895
    WHEN 'cream01-nien-318z' THEN 129
    WHEN 'cream01-nien-319z' THEN 338
    WHEN 'cream01-nien-322z' THEN 831
    WHEN 'cream01-nien-323z' THEN 821
    WHEN 'cream01-nien-326z' THEN 1015
    WHEN 'cream01-nien-327z' THEN 816
    WHEN 'cream01-nien-331z' THEN 928
    WHEN 'cream01-nien-332z' THEN 929
    WHEN 'cream01-s21-325z' THEN 2012
    WHEN 'cream01-s22-325z' THEN 1656
    WHEN 'cream01-s23-325z' THEN 1666
    WHEN 'cream01-s24-325z' THEN 1900
    WHEN 'cream01-seoah-326z' THEN 1099
    WHEN 'cream01-seoah-327z' THEN 1275
    WHEN 'cream01-seoah-328z' THEN 1667
    WHEN 'cream01-seoah-331z' THEN 971
    WHEN 'cream01-seoah-332z' THEN 971
    WHEN 'cream01-seoyeon-101z' THEN 2742
    WHEN 'cream01-seoyeon-102z' THEN 2831
    WHEN 'cream01-seoyeon-103z' THEN 2689
    WHEN 'cream01-seoyeon-104z' THEN 2678
    WHEN 'cream01-seoyeon-105z' THEN 2770
    WHEN 'cream01-seoyeon-106z' THEN 2711
    WHEN 'cream01-seoyeon-107z' THEN 2714
    WHEN 'cream01-seoyeon-108z' THEN 2725
    WHEN 'cream01-seoyeon-109z' THEN 1398
    WHEN 'cream01-seoyeon-110z' THEN 1410
    WHEN 'cream01-seoyeon-111z' THEN 1421
    WHEN 'cream01-seoyeon-112z' THEN 1376
    WHEN 'cream01-seoyeon-113z' THEN 1513
    WHEN 'cream01-seoyeon-114z' THEN 1421
    WHEN 'cream01-seoyeon-115z' THEN 1447
    WHEN 'cream01-seoyeon-116z' THEN 1395
    WHEN 'cream01-seoyeon-117z' THEN 1606
    WHEN 'cream01-seoyeon-118z' THEN 1632
    WHEN 'cream01-seoyeon-119z' THEN 1658
    WHEN 'cream01-seoyeon-120z' THEN 1618
    WHEN 'cream01-seoyeon-304z' THEN 644
    WHEN 'cream01-seoyeon-305z' THEN 692
    WHEN 'cream01-seoyeon-310z' THEN 3806
    WHEN 'cream01-seoyeon-311z' THEN 1058
    WHEN 'cream01-seoyeon-312z' THEN 1053
    WHEN 'cream01-seoyeon-313z' THEN 1023
    WHEN 'cream01-seoyeon-314a' THEN 957
    WHEN 'cream01-seoyeon-315z' THEN 978
    WHEN 'cream01-seoyeon-318z' THEN 127
    WHEN 'cream01-seoyeon-320z' THEN 947
    WHEN 'cream01-seoyeon-321z' THEN 901
    WHEN 'cream01-seoyeon-322z' THEN 659
    WHEN 'cream01-seoyeon-323z' THEN 696
    WHEN 'cream01-seoyeon-326z' THEN 1212
    WHEN 'cream01-seoyeon-327z' THEN 829
    WHEN 'cream01-seoyeon-329z' THEN 2136
    WHEN 'cream01-seoyeon-330z' THEN 1030
    WHEN 'cream01-seoyeon-331z' THEN 974
    WHEN 'cream01-seoyeon-332z' THEN 974
    WHEN 'cream01-shion-101z' THEN 1740
    WHEN 'cream01-shion-102z' THEN 1703
    WHEN 'cream01-shion-103z' THEN 1760
    WHEN 'cream01-shion-104z' THEN 1680
    WHEN 'cream01-shion-105z' THEN 1654
    WHEN 'cream01-shion-106z' THEN 1645
    WHEN 'cream01-shion-107z' THEN 1697
    WHEN 'cream01-shion-108z' THEN 1659
    WHEN 'cream01-shion-109z' THEN 824
    WHEN 'cream01-shion-110z' THEN 893
    WHEN 'cream01-shion-111z' THEN 815
    WHEN 'cream01-shion-112z' THEN 861
    WHEN 'cream01-shion-113z' THEN 878
    WHEN 'cream01-shion-114z' THEN 872
    WHEN 'cream01-shion-115z' THEN 866
    WHEN 'cream01-shion-116z' THEN 892
    WHEN 'cream01-shion-117z' THEN 864
    WHEN 'cream01-shion-118z' THEN 846
    WHEN 'cream01-shion-119z' THEN 779
    WHEN 'cream01-shion-120z' THEN 841
    WHEN 'cream01-shion-202z' THEN 258
    WHEN 'cream01-shion-206z' THEN 242
    WHEN 'cream01-shion-311z' THEN 765
    WHEN 'cream01-shion-312z' THEN 750
    WHEN 'cream01-shion-313z' THEN 760
    WHEN 'cream01-shion-322z' THEN 673
    WHEN 'cream01-shion-323z' THEN 691
    WHEN 'cream01-shion-326z' THEN 1041
    WHEN 'cream01-shion-327z' THEN 754
    WHEN 'cream01-shion-331z' THEN 907
    WHEN 'cream01-shion-332z' THEN 908
    WHEN 'cream01-sohyun-101z' THEN 2258
    WHEN 'cream01-sohyun-102z' THEN 2300
    WHEN 'cream01-sohyun-103z' THEN 2374
    WHEN 'cream01-sohyun-104z' THEN 2284
    WHEN 'cream01-sohyun-105z' THEN 2326
    WHEN 'cream01-sohyun-106z' THEN 2337
    WHEN 'cream01-sohyun-107z' THEN 2343
    WHEN 'cream01-sohyun-108z' THEN 2341
    WHEN 'cream01-sohyun-109z' THEN 1264
    WHEN 'cream01-sohyun-110z' THEN 1282
    WHEN 'cream01-sohyun-111z' THEN 1239
    WHEN 'cream01-sohyun-112z' THEN 1380
    WHEN 'cream01-sohyun-113z' THEN 1359
    WHEN 'cream01-sohyun-114z' THEN 1306
    WHEN 'cream01-sohyun-115z' THEN 1308
    WHEN 'cream01-sohyun-116z' THEN 1322
    WHEN 'cream01-sohyun-117z' THEN 1532
    WHEN 'cream01-sohyun-118z' THEN 1549
    WHEN 'cream01-sohyun-119z' THEN 1541
    WHEN 'cream01-sohyun-120z' THEN 1555
    WHEN 'cream01-sohyun-202z' THEN 354
    WHEN 'cream01-sohyun-204z' THEN 321
    WHEN 'cream01-sohyun-205z' THEN 484
    WHEN 'cream01-sohyun-304z' THEN 621
    WHEN 'cream01-sohyun-305z' THEN 654
    WHEN 'cream01-sohyun-306z' THEN 1749
    WHEN 'cream01-sohyun-307z' THEN 1736
    WHEN 'cream01-sohyun-310z' THEN 3690
    WHEN 'cream01-sohyun-311z' THEN 1056
    WHEN 'cream01-sohyun-312z' THEN 1009
    WHEN 'cream01-sohyun-313z' THEN 1065
    WHEN 'cream01-sohyun-314a' THEN 935
    WHEN 'cream01-sohyun-315z' THEN 1078
    WHEN 'cream01-sohyun-322z' THEN 795
    WHEN 'cream01-sohyun-323z' THEN 841
    WHEN 'cream01-sohyun-326z' THEN 1069
    WHEN 'cream01-sohyun-327z' THEN 721
    WHEN 'cream01-sohyun-331z' THEN 976
    WHEN 'cream01-sohyun-332z' THEN 976
    WHEN 'cream01-soomin-101z' THEN 2425
    WHEN 'cream01-soomin-102z' THEN 2461
    WHEN 'cream01-soomin-103z' THEN 2440
    WHEN 'cream01-soomin-104z' THEN 2473
    WHEN 'cream01-soomin-105z' THEN 2372
    WHEN 'cream01-soomin-106z' THEN 2432
    WHEN 'cream01-soomin-107z' THEN 2487
    WHEN 'cream01-soomin-108z' THEN 2422
    WHEN 'cream01-soomin-109z' THEN 847
    WHEN 'cream01-soomin-110z' THEN 837
    WHEN 'cream01-soomin-111z' THEN 834
    WHEN 'cream01-soomin-112z' THEN 881
    WHEN 'cream01-soomin-113z' THEN 915
    WHEN 'cream01-soomin-114z' THEN 826
    WHEN 'cream01-soomin-115z' THEN 837
    WHEN 'cream01-soomin-116z' THEN 876
    WHEN 'cream01-soomin-117z' THEN 919
    WHEN 'cream01-soomin-118z' THEN 806
    WHEN 'cream01-soomin-119z' THEN 932
    WHEN 'cream01-soomin-120z' THEN 916
    WHEN 'cream01-soomin-202z' THEN 289
    WHEN 'cream01-soomin-205z' THEN 253
    WHEN 'cream01-soomin-206z' THEN 258
    WHEN 'cream01-soomin-207a' THEN 1556
    WHEN 'cream01-soomin-208a' THEN 1617
    WHEN 'cream01-soomin-304z' THEN 596
    WHEN 'cream01-soomin-305z' THEN 662
    WHEN 'cream01-soomin-310z' THEN 3840
    WHEN 'cream01-soomin-311z' THEN 470
    WHEN 'cream01-soomin-312z' THEN 478
    WHEN 'cream01-soomin-313z' THEN 453
    WHEN 'cream01-soomin-314a' THEN 801
    WHEN 'cream01-soomin-315z' THEN 1040
    WHEN 'cream01-soomin-319z' THEN 338
    WHEN 'cream01-soomin-320z' THEN 1075
    WHEN 'cream01-soomin-321z' THEN 907
    WHEN 'cream01-soomin-322z' THEN 666
    WHEN 'cream01-soomin-323z' THEN 701
    WHEN 'cream01-soomin-326z' THEN 1174
    WHEN 'cream01-soomin-327z' THEN 936
    WHEN 'cream01-soomin-330z' THEN 1085
    WHEN 'cream01-soomin-331z' THEN 949
    WHEN 'cream01-soomin-332z' THEN 949
    WHEN 'cream01-sullin-326z' THEN 1164
    WHEN 'cream01-sullin-327z' THEN 1242
    WHEN 'cream01-sullin-328z' THEN 1656
    WHEN 'cream01-sullin-331z' THEN 1011
    WHEN 'cream01-sullin-332z' THEN 1012
    WHEN 'cream01-xinyu-101z' THEN 2436
    WHEN 'cream01-xinyu-102z' THEN 2327
    WHEN 'cream01-xinyu-103z' THEN 2338
    WHEN 'cream01-xinyu-104z' THEN 2338
    WHEN 'cream01-xinyu-105z' THEN 2352
    WHEN 'cream01-xinyu-106z' THEN 2386
    WHEN 'cream01-xinyu-107z' THEN 2244
    WHEN 'cream01-xinyu-108z' THEN 2345
    WHEN 'cream01-xinyu-109z' THEN 1129
    WHEN 'cream01-xinyu-110z' THEN 1223
    WHEN 'cream01-xinyu-111z' THEN 1233
    WHEN 'cream01-xinyu-112z' THEN 1215
    WHEN 'cream01-xinyu-113z' THEN 1174
    WHEN 'cream01-xinyu-114z' THEN 1194
    WHEN 'cream01-xinyu-115z' THEN 1284
    WHEN 'cream01-xinyu-116z' THEN 1177
    WHEN 'cream01-xinyu-117z' THEN 1304
    WHEN 'cream01-xinyu-118z' THEN 1395
    WHEN 'cream01-xinyu-119z' THEN 1335
    WHEN 'cream01-xinyu-120z' THEN 1333
    WHEN 'cream01-xinyu-201z' THEN 394
    WHEN 'cream01-xinyu-206z' THEN 470
    WHEN 'cream01-xinyu-304z' THEN 666
    WHEN 'cream01-xinyu-305z' THEN 630
    WHEN 'cream01-xinyu-310z' THEN 3754
    WHEN 'cream01-xinyu-311z' THEN 1096
    WHEN 'cream01-xinyu-312z' THEN 1095
    WHEN 'cream01-xinyu-313z' THEN 1088
    WHEN 'cream01-xinyu-314a' THEN 947
    WHEN 'cream01-xinyu-315z' THEN 980
    WHEN 'cream01-xinyu-319z' THEN 345
    WHEN 'cream01-xinyu-322z' THEN 683
    WHEN 'cream01-xinyu-323z' THEN 603
    WHEN 'cream01-xinyu-326z' THEN 1080
    WHEN 'cream01-xinyu-327z' THEN 760
    WHEN 'cream01-xinyu-331z' THEN 957
    WHEN 'cream01-xinyu-332z' THEN 957
    WHEN 'cream01-yeonji-101z' THEN 2326
    WHEN 'cream01-yeonji-102z' THEN 2435
    WHEN 'cream01-yeonji-103z' THEN 2284
    WHEN 'cream01-yeonji-104z' THEN 2456
    WHEN 'cream01-yeonji-105z' THEN 2342
    WHEN 'cream01-yeonji-106z' THEN 2374
    WHEN 'cream01-yeonji-107z' THEN 2354
    WHEN 'cream01-yeonji-108z' THEN 2303
    WHEN 'cream01-yeonji-109z' THEN 755
    WHEN 'cream01-yeonji-110z' THEN 738
    WHEN 'cream01-yeonji-111z' THEN 758
    WHEN 'cream01-yeonji-112z' THEN 878
    WHEN 'cream01-yeonji-113z' THEN 718
    WHEN 'cream01-yeonji-114z' THEN 735
    WHEN 'cream01-yeonji-115z' THEN 731
    WHEN 'cream01-yeonji-116z' THEN 762
    WHEN 'cream01-yeonji-117z' THEN 786
    WHEN 'cream01-yeonji-118z' THEN 771
    WHEN 'cream01-yeonji-119z' THEN 758
    WHEN 'cream01-yeonji-120z' THEN 771
    WHEN 'cream01-yeonji-206z' THEN 213
    WHEN 'cream01-yeonji-207a' THEN 1572
    WHEN 'cream01-yeonji-208a' THEN 1787
    WHEN 'cream01-yeonji-304z' THEN 624
    WHEN 'cream01-yeonji-305z' THEN 620
    WHEN 'cream01-yeonji-306z' THEN 995
    WHEN 'cream01-yeonji-307z' THEN 929
    WHEN 'cream01-yeonji-310z' THEN 3686
    WHEN 'cream01-yeonji-312z' THEN 384
    WHEN 'cream01-yeonji-313z' THEN 401
    WHEN 'cream01-yeonji-314a' THEN 795
    WHEN 'cream01-yeonji-315z' THEN 1044
    WHEN 'cream01-yeonji-318z' THEN 129
    WHEN 'cream01-yeonji-322z' THEN 785
    WHEN 'cream01-yeonji-323z' THEN 864
    WHEN 'cream01-yeonji-326z' THEN 1043
    WHEN 'cream01-yeonji-327z' THEN 771
    WHEN 'cream01-yeonji-331z' THEN 988
    WHEN 'cream01-yeonji-332z' THEN 988
    WHEN 'cream01-yooyeon-101z' THEN 3660
    WHEN 'cream01-yooyeon-102z' THEN 3702
    WHEN 'cream01-yooyeon-103z' THEN 3733
    WHEN 'cream01-yooyeon-104z' THEN 3681
    WHEN 'cream01-yooyeon-105z' THEN 3771
    WHEN 'cream01-yooyeon-106z' THEN 3622
    WHEN 'cream01-yooyeon-107z' THEN 3628
    WHEN 'cream01-yooyeon-108z' THEN 3629
    WHEN 'cream01-yooyeon-109z' THEN 1476
    WHEN 'cream01-yooyeon-110z' THEN 1528
    WHEN 'cream01-yooyeon-111z' THEN 1551
    WHEN 'cream01-yooyeon-112z' THEN 1562
    WHEN 'cream01-yooyeon-113z' THEN 1552
    WHEN 'cream01-yooyeon-114z' THEN 1521
    WHEN 'cream01-yooyeon-115z' THEN 1568
    WHEN 'cream01-yooyeon-116z' THEN 1546
    WHEN 'cream01-yooyeon-117z' THEN 1936
    WHEN 'cream01-yooyeon-118z' THEN 1938
    WHEN 'cream01-yooyeon-119z' THEN 1977
    WHEN 'cream01-yooyeon-120z' THEN 1871
    WHEN 'cream01-yooyeon-204z' THEN 381
    WHEN 'cream01-yooyeon-207a' THEN 1579
    WHEN 'cream01-yooyeon-208a' THEN 1522
    WHEN 'cream01-yooyeon-303z' THEN 1593
    WHEN 'cream01-yooyeon-304z' THEN 636
    WHEN 'cream01-yooyeon-305z' THEN 627
    WHEN 'cream01-yooyeon-310z' THEN 3686
    WHEN 'cream01-yooyeon-311z' THEN 1153
    WHEN 'cream01-yooyeon-312z' THEN 1204
    WHEN 'cream01-yooyeon-313z' THEN 1219
    WHEN 'cream01-yooyeon-314a' THEN 803
    WHEN 'cream01-yooyeon-315z' THEN 1048
    WHEN 'cream01-yooyeon-320z' THEN 973
    WHEN 'cream01-yooyeon-321z' THEN 941
    WHEN 'cream01-yooyeon-322z' THEN 772
    WHEN 'cream01-yooyeon-323z' THEN 815
    WHEN 'cream01-yooyeon-326z' THEN 1230
    WHEN 'cream01-yooyeon-327z' THEN 917
    WHEN 'cream01-yooyeon-331z' THEN 936
    WHEN 'cream01-yooyeon-332z' THEN 936
    WHEN 'cream01-yubin-101z' THEN 2575
    WHEN 'cream01-yubin-102z' THEN 2384
    WHEN 'cream01-yubin-103z' THEN 2627
    WHEN 'cream01-yubin-104z' THEN 2532
    WHEN 'cream01-yubin-105z' THEN 2459
    WHEN 'cream01-yubin-106z' THEN 2518
    WHEN 'cream01-yubin-107z' THEN 2535
    WHEN 'cream01-yubin-108z' THEN 2485
    WHEN 'cream01-yubin-109z' THEN 968
    WHEN 'cream01-yubin-110z' THEN 970
    WHEN 'cream01-yubin-111z' THEN 936
    WHEN 'cream01-yubin-112z' THEN 993
    WHEN 'cream01-yubin-113z' THEN 991
    WHEN 'cream01-yubin-114z' THEN 943
    WHEN 'cream01-yubin-115z' THEN 989
    WHEN 'cream01-yubin-116z' THEN 988
    WHEN 'cream01-yubin-117z' THEN 1072
    WHEN 'cream01-yubin-118z' THEN 1045
    WHEN 'cream01-yubin-119z' THEN 1036
    WHEN 'cream01-yubin-120z' THEN 1050
    WHEN 'cream01-yubin-202z' THEN 291
    WHEN 'cream01-yubin-206z' THEN 333
    WHEN 'cream01-yubin-303z' THEN 1613
    WHEN 'cream01-yubin-304z' THEN 688
    WHEN 'cream01-yubin-305z' THEN 685
    WHEN 'cream01-yubin-310z' THEN 3768
    WHEN 'cream01-yubin-311z' THEN 790
    WHEN 'cream01-yubin-312z' THEN 805
    WHEN 'cream01-yubin-313z' THEN 793
    WHEN 'cream01-yubin-314a' THEN 943
    WHEN 'cream01-yubin-315z' THEN 931
    WHEN 'cream01-yubin-319z' THEN 340
    WHEN 'cream01-yubin-320z' THEN 970
    WHEN 'cream01-yubin-321z' THEN 928
    WHEN 'cream01-yubin-322z' THEN 717
    WHEN 'cream01-yubin-323z' THEN 667
    WHEN 'cream01-yubin-326z' THEN 1226
    WHEN 'cream01-yubin-327z' THEN 924
    WHEN 'cream01-yubin-331z' THEN 881
    WHEN 'cream01-yubin-332z' THEN 881
    WHEN 'cream02-jiyeon-354z' THEN 270
    WHEN 'cream02-kaede-354z' THEN 252
    WHEN 'cream02-lynn-354z' THEN 289
    WHEN 'cream02-shion-354z' THEN 248
    WHEN 'cream02-sohyun-354z' THEN 279
    WHEN 'cream02-sullin-354z' THEN 287
    WHEN 'cream02-yubin-301a' THEN 6060
    WHEN 'cream02-yubin-334a' THEN 172
    WHEN 'divine01-chaewon-101z' THEN 4348
    WHEN 'divine01-chaewon-102z' THEN 3753
    WHEN 'divine01-chaewon-103z' THEN 3852
    WHEN 'divine01-chaewon-104z' THEN 3846
    WHEN 'divine01-chaewon-105z' THEN 3916
    WHEN 'divine01-chaewon-106z' THEN 3823
    WHEN 'divine01-chaewon-107z' THEN 3816
    WHEN 'divine01-chaewon-108z' THEN 3710
    WHEN 'divine01-chaewon-109z' THEN 3223
    WHEN 'divine01-chaewon-110z' THEN 2983
    WHEN 'divine01-chaewon-111z' THEN 3013
    WHEN 'divine01-chaewon-112z' THEN 3046
    WHEN 'divine01-chaewon-113z' THEN 2926
    WHEN 'divine01-chaewon-114z' THEN 2988
    WHEN 'divine01-chaewon-115z' THEN 3101
    WHEN 'divine01-chaewon-116z' THEN 3131
    WHEN 'divine01-chaewon-117z' THEN 3910
    WHEN 'divine01-chaewon-118z' THEN 3671
    WHEN 'divine01-chaewon-119z' THEN 3797
    WHEN 'divine01-chaewon-120z' THEN 3774
    WHEN 'divine01-chaewon-201z' THEN 592
    WHEN 'divine01-chaewon-202z' THEN 535
    WHEN 'divine01-chaewon-203z' THEN 670
    WHEN 'divine01-chaewon-204z' THEN 671
    WHEN 'divine01-chaewon-205z' THEN 1106
    WHEN 'divine01-chaewon-206z' THEN 1121
    WHEN 'divine01-chaewon-301a' THEN 632
    WHEN 'divine01-chaewon-302a' THEN 665
    WHEN 'divine01-chaewon-303a' THEN 680
    WHEN 'divine01-chaewon-304a' THEN 632
    WHEN 'divine01-chaewon-305a' THEN 197
    WHEN 'divine01-chaewon-306a' THEN 217
    WHEN 'divine01-chaewon-307a' THEN 230
    WHEN 'divine01-chaewon-308a' THEN 219
    WHEN 'divine01-chaewon-309a' THEN 305
    WHEN 'divine01-chaewon-309z' THEN 1273
    WHEN 'divine01-chaewon-310z' THEN 397
    WHEN 'divine01-chaewon-313z' THEN 2871
    WHEN 'divine01-chaewon-314z' THEN 1019
    WHEN 'divine01-chaewon-315z' THEN 1034
    WHEN 'divine01-chaewon-318z' THEN 2331
    WHEN 'divine01-chaewon-319z' THEN 2370
    WHEN 'divine01-chaewon-322a' THEN 892
    WHEN 'divine01-chaewon-324z' THEN 1639
    WHEN 'divine01-chaewon-325z' THEN 1703
    WHEN 'divine01-chaewon-326z' THEN 1693
    WHEN 'divine01-chaewon-329z' THEN 1414
    WHEN 'divine01-chaewon-330z' THEN 5501
    WHEN 'divine01-chaewon-338z' THEN 1650
    WHEN 'divine01-chaeyeon-101z' THEN 4458
    WHEN 'divine01-chaeyeon-102z' THEN 3374
    WHEN 'divine01-chaeyeon-103z' THEN 3488
    WHEN 'divine01-chaeyeon-104z' THEN 3487
    WHEN 'divine01-chaeyeon-105z' THEN 3568
    WHEN 'divine01-chaeyeon-106z' THEN 3507
    WHEN 'divine01-chaeyeon-107z' THEN 3445
    WHEN 'divine01-chaeyeon-108z' THEN 3512
    WHEN 'divine01-chaeyeon-109z' THEN 2664
    WHEN 'divine01-chaeyeon-110z' THEN 2430
    WHEN 'divine01-chaeyeon-111z' THEN 2398
    WHEN 'divine01-chaeyeon-112z' THEN 2484
    WHEN 'divine01-chaeyeon-113z' THEN 2429
    WHEN 'divine01-chaeyeon-114z' THEN 2534
    WHEN 'divine01-chaeyeon-115z' THEN 2412
    WHEN 'divine01-chaeyeon-116z' THEN 2448
    WHEN 'divine01-chaeyeon-117z' THEN 3083
    WHEN 'divine01-chaeyeon-118z' THEN 2986
    WHEN 'divine01-chaeyeon-119z' THEN 2887
    WHEN 'divine01-chaeyeon-120z' THEN 2961
    WHEN 'divine01-chaeyeon-201z' THEN 467
    WHEN 'divine01-chaeyeon-202z' THEN 475
    WHEN 'divine01-chaeyeon-206z' THEN 794
    WHEN 'divine01-chaeyeon-209z' THEN 151
    WHEN 'divine01-chaeyeon-301a' THEN 567
    WHEN 'divine01-chaeyeon-302a' THEN 625
    WHEN 'divine01-chaeyeon-303a' THEN 625
    WHEN 'divine01-chaeyeon-304a' THEN 644
    WHEN 'divine01-chaeyeon-306a' THEN 250
    WHEN 'divine01-chaeyeon-307a' THEN 239
    WHEN 'divine01-chaeyeon-308a' THEN 217
    WHEN 'divine01-chaeyeon-309a' THEN 280
    WHEN 'divine01-chaeyeon-309z' THEN 1229
    WHEN 'divine01-chaeyeon-310z' THEN 393
    WHEN 'divine01-chaeyeon-313z' THEN 2876
    WHEN 'divine01-chaeyeon-314z' THEN 961
    WHEN 'divine01-chaeyeon-315z' THEN 1028
    WHEN 'divine01-chaeyeon-316z' THEN 1149
    WHEN 'divine01-chaeyeon-322a' THEN 906
    WHEN 'divine01-chaeyeon-324z' THEN 646
    WHEN 'divine01-chaeyeon-325z' THEN 631
    WHEN 'divine01-chaeyeon-326z' THEN 667
    WHEN 'divine01-chaeyeon-329z' THEN 1419
    WHEN 'divine01-chaeyeon-330z' THEN 5499
    WHEN 'divine01-chaeyeon-337z' THEN 2058
    WHEN 'divine01-chaeyeon-338z' THEN 1638
    WHEN 'divine01-dahyun-101z' THEN 4008
    WHEN 'divine01-dahyun-102z' THEN 3583
    WHEN 'divine01-dahyun-103z' THEN 3597
    WHEN 'divine01-dahyun-104z' THEN 3510
    WHEN 'divine01-dahyun-105z' THEN 3694
    WHEN 'divine01-dahyun-106z' THEN 3465
    WHEN 'divine01-dahyun-107z' THEN 3530
    WHEN 'divine01-dahyun-108z' THEN 3477
    WHEN 'divine01-dahyun-109z' THEN 2469
    WHEN 'divine01-dahyun-110z' THEN 2380
    WHEN 'divine01-dahyun-111z' THEN 2377
    WHEN 'divine01-dahyun-112z' THEN 2360
    WHEN 'divine01-dahyun-113z' THEN 2370
    WHEN 'divine01-dahyun-114z' THEN 2362
    WHEN 'divine01-dahyun-115z' THEN 2383
    WHEN 'divine01-dahyun-116z' THEN 2407
    WHEN 'divine01-dahyun-117z' THEN 2993
    WHEN 'divine01-dahyun-118z' THEN 2838
    WHEN 'divine01-dahyun-119z' THEN 2755
    WHEN 'divine01-dahyun-120z' THEN 2716
    WHEN 'divine01-dahyun-201z' THEN 425
    WHEN 'divine01-dahyun-202z' THEN 469
    WHEN 'divine01-dahyun-203z' THEN 430
    WHEN 'divine01-dahyun-205z' THEN 692
    WHEN 'divine01-dahyun-206z' THEN 726
    WHEN 'divine01-dahyun-301a' THEN 663
    WHEN 'divine01-dahyun-302a' THEN 619
    WHEN 'divine01-dahyun-303a' THEN 576
    WHEN 'divine01-dahyun-304a' THEN 657
    WHEN 'divine01-dahyun-305a' THEN 240
    WHEN 'divine01-dahyun-306a' THEN 257
    WHEN 'divine01-dahyun-307a' THEN 243
    WHEN 'divine01-dahyun-308a' THEN 264
    WHEN 'divine01-dahyun-309a' THEN 322
    WHEN 'divine01-dahyun-309z' THEN 1185
    WHEN 'divine01-dahyun-310z' THEN 433
    WHEN 'divine01-dahyun-313z' THEN 2794
    WHEN 'divine01-dahyun-314z' THEN 1007
    WHEN 'divine01-dahyun-315z' THEN 1040
    WHEN 'divine01-dahyun-322a' THEN 951
    WHEN 'divine01-dahyun-324z' THEN 679
    WHEN 'divine01-dahyun-325z' THEN 681
    WHEN 'divine01-dahyun-326z' THEN 655
    WHEN 'divine01-dahyun-327z' THEN 2373
    WHEN 'divine01-dahyun-329z' THEN 1430
    WHEN 'divine01-dahyun-338z' THEN 1660
    WHEN 'divine01-hayeon-101z' THEN 3713
    WHEN 'divine01-hayeon-102z' THEN 3469
    WHEN 'divine01-hayeon-103z' THEN 3462
    WHEN 'divine01-hayeon-104z' THEN 3422
    WHEN 'divine01-hayeon-105z' THEN 3416
    WHEN 'divine01-hayeon-106z' THEN 3543
    WHEN 'divine01-hayeon-107z' THEN 3420
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('cream01-nien-119z', 965),
    ('cream01-nien-120z', 1024),
    ('cream01-nien-304z', 683),
    ('cream01-nien-305z', 620),
    ('cream01-nien-306z', 1185),
    ('cream01-nien-307z', 1209),
    ('cream01-nien-310z', 3303),
    ('cream01-nien-311z', 549),
    ('cream01-nien-312z', 582),
    ('cream01-nien-313z', 569),
    ('cream01-nien-314a', 931),
    ('cream01-nien-315z', 1000),
    ('cream01-nien-316z', 966),
    ('cream01-nien-317z', 876),
    ('cream01-nien-318z', 128),
    ('cream01-nien-319z', 335),
    ('cream01-nien-322z', 811),
    ('cream01-nien-323z', 805),
    ('cream01-nien-326z', 992),
    ('cream01-nien-327z', 798),
    ('cream01-nien-331z', 886),
    ('cream01-nien-332z', 876),
    ('cream01-s21-325z', 1785),
    ('cream01-s22-325z', 1509),
    ('cream01-s23-325z', 1507),
    ('cream01-s24-325z', 1723),
    ('cream01-seoah-326z', 1059),
    ('cream01-seoah-327z', 1220),
    ('cream01-seoah-328z', 1642),
    ('cream01-seoah-331z', 946),
    ('cream01-seoah-332z', 925),
    ('cream01-seoyeon-101z', 2676),
    ('cream01-seoyeon-102z', 2754),
    ('cream01-seoyeon-103z', 2637),
    ('cream01-seoyeon-104z', 2614),
    ('cream01-seoyeon-105z', 2713),
    ('cream01-seoyeon-106z', 2640),
    ('cream01-seoyeon-107z', 2649),
    ('cream01-seoyeon-108z', 2657),
    ('cream01-seoyeon-109z', 1350),
    ('cream01-seoyeon-110z', 1358),
    ('cream01-seoyeon-111z', 1349),
    ('cream01-seoyeon-112z', 1332),
    ('cream01-seoyeon-113z', 1464),
    ('cream01-seoyeon-114z', 1374),
    ('cream01-seoyeon-115z', 1405),
    ('cream01-seoyeon-116z', 1332),
    ('cream01-seoyeon-117z', 1555),
    ('cream01-seoyeon-118z', 1585),
    ('cream01-seoyeon-119z', 1604),
    ('cream01-seoyeon-120z', 1557),
    ('cream01-seoyeon-304z', 639),
    ('cream01-seoyeon-305z', 690),
    ('cream01-seoyeon-310z', 3679),
    ('cream01-seoyeon-311z', 1045),
    ('cream01-seoyeon-312z', 1042),
    ('cream01-seoyeon-313z', 1015),
    ('cream01-seoyeon-314a', 951),
    ('cream01-seoyeon-315z', 975),
    ('cream01-seoyeon-318z', 126),
    ('cream01-seoyeon-320z', 939),
    ('cream01-seoyeon-321z', 898),
    ('cream01-seoyeon-322z', 658),
    ('cream01-seoyeon-323z', 691),
    ('cream01-seoyeon-326z', 1199),
    ('cream01-seoyeon-327z', 827),
    ('cream01-seoyeon-329z', 2090),
    ('cream01-seoyeon-330z', 1020),
    ('cream01-seoyeon-331z', 964),
    ('cream01-seoyeon-332z', 951),
    ('cream01-shion-101z', 1652),
    ('cream01-shion-102z', 1629),
    ('cream01-shion-103z', 1683),
    ('cream01-shion-104z', 1600),
    ('cream01-shion-105z', 1575),
    ('cream01-shion-106z', 1571),
    ('cream01-shion-107z', 1610),
    ('cream01-shion-108z', 1562),
    ('cream01-shion-109z', 766),
    ('cream01-shion-110z', 829),
    ('cream01-shion-111z', 755),
    ('cream01-shion-112z', 793),
    ('cream01-shion-113z', 812),
    ('cream01-shion-114z', 811),
    ('cream01-shion-115z', 786),
    ('cream01-shion-116z', 821),
    ('cream01-shion-117z', 802),
    ('cream01-shion-118z', 786),
    ('cream01-shion-119z', 710),
    ('cream01-shion-120z', 760),
    ('cream01-shion-202z', 257),
    ('cream01-shion-206z', 241),
    ('cream01-shion-311z', 750),
    ('cream01-shion-312z', 736),
    ('cream01-shion-313z', 755),
    ('cream01-shion-322z', 653),
    ('cream01-shion-323z', 671),
    ('cream01-shion-326z', 1005),
    ('cream01-shion-327z', 723),
    ('cream01-shion-331z', 852),
    ('cream01-shion-332z', 817),
    ('cream01-sohyun-101z', 2191),
    ('cream01-sohyun-102z', 2226),
    ('cream01-sohyun-103z', 2307),
    ('cream01-sohyun-104z', 2223),
    ('cream01-sohyun-105z', 2258),
    ('cream01-sohyun-106z', 2276),
    ('cream01-sohyun-107z', 2280),
    ('cream01-sohyun-108z', 2282),
    ('cream01-sohyun-109z', 1204),
    ('cream01-sohyun-110z', 1214),
    ('cream01-sohyun-111z', 1169),
    ('cream01-sohyun-112z', 1318),
    ('cream01-sohyun-113z', 1303),
    ('cream01-sohyun-114z', 1238),
    ('cream01-sohyun-115z', 1242),
    ('cream01-sohyun-116z', 1256),
    ('cream01-sohyun-117z', 1479),
    ('cream01-sohyun-118z', 1498),
    ('cream01-sohyun-119z', 1484),
    ('cream01-sohyun-120z', 1501),
    ('cream01-sohyun-202z', 352),
    ('cream01-sohyun-204z', 320),
    ('cream01-sohyun-205z', 481),
    ('cream01-sohyun-304z', 616),
    ('cream01-sohyun-305z', 650),
    ('cream01-sohyun-306z', 1689),
    ('cream01-sohyun-307z', 1686),
    ('cream01-sohyun-310z', 3548),
    ('cream01-sohyun-311z', 1044),
    ('cream01-sohyun-312z', 998),
    ('cream01-sohyun-313z', 1059),
    ('cream01-sohyun-314a', 929),
    ('cream01-sohyun-315z', 1068),
    ('cream01-sohyun-322z', 788),
    ('cream01-sohyun-323z', 824),
    ('cream01-sohyun-326z', 1051),
    ('cream01-sohyun-327z', 710),
    ('cream01-sohyun-331z', 960),
    ('cream01-sohyun-332z', 938),
    ('cream01-soomin-101z', 2355),
    ('cream01-soomin-102z', 2386),
    ('cream01-soomin-103z', 2372),
    ('cream01-soomin-104z', 2406),
    ('cream01-soomin-105z', 2298),
    ('cream01-soomin-106z', 2355),
    ('cream01-soomin-107z', 2403),
    ('cream01-soomin-108z', 2354),
    ('cream01-soomin-109z', 786),
    ('cream01-soomin-110z', 784),
    ('cream01-soomin-111z', 769),
    ('cream01-soomin-112z', 816),
    ('cream01-soomin-113z', 859),
    ('cream01-soomin-114z', 770),
    ('cream01-soomin-115z', 783),
    ('cream01-soomin-116z', 816),
    ('cream01-soomin-117z', 865),
    ('cream01-soomin-118z', 756),
    ('cream01-soomin-119z', 862),
    ('cream01-soomin-120z', 829),
    ('cream01-soomin-202z', 288),
    ('cream01-soomin-205z', 252),
    ('cream01-soomin-206z', 257),
    ('cream01-soomin-207a', 1542),
    ('cream01-soomin-208a', 1604),
    ('cream01-soomin-304z', 587),
    ('cream01-soomin-305z', 651),
    ('cream01-soomin-310z', 3556),
    ('cream01-soomin-311z', 465),
    ('cream01-soomin-312z', 476),
    ('cream01-soomin-313z', 447),
    ('cream01-soomin-314a', 788),
    ('cream01-soomin-315z', 1026),
    ('cream01-soomin-319z', 337),
    ('cream01-soomin-320z', 1039),
    ('cream01-soomin-321z', 889),
    ('cream01-soomin-322z', 643),
    ('cream01-soomin-323z', 690),
    ('cream01-soomin-326z', 1131),
    ('cream01-soomin-327z', 909),
    ('cream01-soomin-330z', 1048),
    ('cream01-soomin-331z', 907),
    ('cream01-soomin-332z', 893),
    ('cream01-sullin-326z', 1108),
    ('cream01-sullin-327z', 1175),
    ('cream01-sullin-328z', 1613),
    ('cream01-sullin-331z', 943),
    ('cream01-sullin-332z', 918),
    ('cream01-xinyu-101z', 2369),
    ('cream01-xinyu-102z', 2271),
    ('cream01-xinyu-103z', 2272),
    ('cream01-xinyu-104z', 2284),
    ('cream01-xinyu-105z', 2280),
    ('cream01-xinyu-106z', 2317),
    ('cream01-xinyu-107z', 2182),
    ('cream01-xinyu-108z', 2278),
    ('cream01-xinyu-109z', 1079),
    ('cream01-xinyu-110z', 1153),
    ('cream01-xinyu-111z', 1163),
    ('cream01-xinyu-112z', 1160),
    ('cream01-xinyu-113z', 1105),
    ('cream01-xinyu-114z', 1125),
    ('cream01-xinyu-115z', 1211),
    ('cream01-xinyu-116z', 1105),
    ('cream01-xinyu-117z', 1252),
    ('cream01-xinyu-118z', 1335),
    ('cream01-xinyu-119z', 1290),
    ('cream01-xinyu-120z', 1281),
    ('cream01-xinyu-201z', 393),
    ('cream01-xinyu-206z', 469),
    ('cream01-xinyu-304z', 660),
    ('cream01-xinyu-305z', 625),
    ('cream01-xinyu-310z', 3584),
    ('cream01-xinyu-311z', 1074),
    ('cream01-xinyu-312z', 1085),
    ('cream01-xinyu-313z', 1080),
    ('cream01-xinyu-314a', 931),
    ('cream01-xinyu-315z', 976),
    ('cream01-xinyu-319z', 344),
    ('cream01-xinyu-322z', 678),
    ('cream01-xinyu-323z', 590),
    ('cream01-xinyu-326z', 1065),
    ('cream01-xinyu-327z', 754),
    ('cream01-xinyu-331z', 931),
    ('cream01-xinyu-332z', 914),
    ('cream01-yeonji-101z', 2254),
    ('cream01-yeonji-102z', 2369),
    ('cream01-yeonji-103z', 2207),
    ('cream01-yeonji-104z', 2391),
    ('cream01-yeonji-105z', 2265),
    ('cream01-yeonji-106z', 2272),
    ('cream01-yeonji-107z', 2267),
    ('cream01-yeonji-108z', 2223),
    ('cream01-yeonji-109z', 694),
    ('cream01-yeonji-110z', 673),
    ('cream01-yeonji-111z', 692),
    ('cream01-yeonji-112z', 790),
    ('cream01-yeonji-113z', 655),
    ('cream01-yeonji-114z', 679),
    ('cream01-yeonji-115z', 676),
    ('cream01-yeonji-116z', 693),
    ('cream01-yeonji-117z', 718),
    ('cream01-yeonji-118z', 729),
    ('cream01-yeonji-119z', 693),
    ('cream01-yeonji-120z', 701),
    ('cream01-yeonji-206z', 212),
    ('cream01-yeonji-207a', 1559),
    ('cream01-yeonji-208a', 1776),
    ('cream01-yeonji-304z', 610),
    ('cream01-yeonji-305z', 606),
    ('cream01-yeonji-306z', 971),
    ('cream01-yeonji-307z', 903),
    ('cream01-yeonji-310z', 3354),
    ('cream01-yeonji-312z', 378),
    ('cream01-yeonji-313z', 397),
    ('cream01-yeonji-314a', 782),
    ('cream01-yeonji-315z', 1026),
    ('cream01-yeonji-318z', 128),
    ('cream01-yeonji-322z', 749),
    ('cream01-yeonji-323z', 836),
    ('cream01-yeonji-326z', 1013),
    ('cream01-yeonji-327z', 753),
    ('cream01-yeonji-331z', 954),
    ('cream01-yeonji-332z', 945),
    ('cream01-yooyeon-101z', 3601),
    ('cream01-yooyeon-102z', 3635),
    ('cream01-yooyeon-103z', 3680),
    ('cream01-yooyeon-104z', 3623),
    ('cream01-yooyeon-105z', 3707),
    ('cream01-yooyeon-106z', 3557),
    ('cream01-yooyeon-107z', 3563),
    ('cream01-yooyeon-108z', 3580),
    ('cream01-yooyeon-109z', 1418),
    ('cream01-yooyeon-110z', 1467),
    ('cream01-yooyeon-111z', 1500),
    ('cream01-yooyeon-112z', 1513),
    ('cream01-yooyeon-113z', 1507),
    ('cream01-yooyeon-114z', 1478),
    ('cream01-yooyeon-115z', 1529),
    ('cream01-yooyeon-116z', 1489),
    ('cream01-yooyeon-117z', 1877),
    ('cream01-yooyeon-118z', 1890),
    ('cream01-yooyeon-119z', 1925),
    ('cream01-yooyeon-120z', 1834),
    ('cream01-yooyeon-204z', 380),
    ('cream01-yooyeon-207a', 1572),
    ('cream01-yooyeon-208a', 1521),
    ('cream01-yooyeon-303z', 1567),
    ('cream01-yooyeon-304z', 626),
    ('cream01-yooyeon-305z', 621),
    ('cream01-yooyeon-310z', 3566),
    ('cream01-yooyeon-311z', 1144),
    ('cream01-yooyeon-312z', 1189),
    ('cream01-yooyeon-313z', 1210),
    ('cream01-yooyeon-314a', 800),
    ('cream01-yooyeon-315z', 1046),
    ('cream01-yooyeon-320z', 966),
    ('cream01-yooyeon-321z', 935),
    ('cream01-yooyeon-322z', 765),
    ('cream01-yooyeon-323z', 811),
    ('cream01-yooyeon-326z', 1219),
    ('cream01-yooyeon-327z', 912),
    ('cream01-yooyeon-331z', 933),
    ('cream01-yooyeon-332z', 907),
    ('cream01-yubin-101z', 2497),
    ('cream01-yubin-102z', 2334),
    ('cream01-yubin-103z', 2556),
    ('cream01-yubin-104z', 2474),
    ('cream01-yubin-105z', 2396),
    ('cream01-yubin-106z', 2432),
    ('cream01-yubin-107z', 2463),
    ('cream01-yubin-108z', 2399),
    ('cream01-yubin-109z', 891),
    ('cream01-yubin-110z', 899),
    ('cream01-yubin-111z', 886),
    ('cream01-yubin-112z', 922),
    ('cream01-yubin-113z', 918),
    ('cream01-yubin-114z', 888),
    ('cream01-yubin-115z', 911),
    ('cream01-yubin-116z', 920),
    ('cream01-yubin-117z', 997),
    ('cream01-yubin-118z', 971),
    ('cream01-yubin-119z', 984),
    ('cream01-yubin-120z', 975),
    ('cream01-yubin-202z', 290),
    ('cream01-yubin-206z', 332),
    ('cream01-yubin-303z', 1578),
    ('cream01-yubin-304z', 672),
    ('cream01-yubin-305z', 680),
    ('cream01-yubin-310z', 3540),
    ('cream01-yubin-311z', 784),
    ('cream01-yubin-312z', 791),
    ('cream01-yubin-313z', 783),
    ('cream01-yubin-314a', 932),
    ('cream01-yubin-315z', 925),
    ('cream01-yubin-319z', 337),
    ('cream01-yubin-320z', 938),
    ('cream01-yubin-321z', 911),
    ('cream01-yubin-322z', 704),
    ('cream01-yubin-323z', 649),
    ('cream01-yubin-326z', 1189),
    ('cream01-yubin-327z', 909),
    ('cream01-yubin-331z', 864),
    ('cream01-yubin-332z', 851),
    ('cream02-jiyeon-354z', 212),
    ('cream02-kaede-354z', 192),
    ('cream02-lynn-354z', 226),
    ('cream02-shion-354z', 208),
    ('cream02-sohyun-354z', 216),
    ('cream02-sullin-354z', 230),
    ('cream02-yubin-301a', 6053),
    ('cream02-yubin-334a', 166),
    ('divine01-chaewon-101z', 3990),
    ('divine01-chaewon-102z', 3412),
    ('divine01-chaewon-103z', 3495),
    ('divine01-chaewon-104z', 3462),
    ('divine01-chaewon-105z', 3524),
    ('divine01-chaewon-106z', 3452),
    ('divine01-chaewon-107z', 3482),
    ('divine01-chaewon-108z', 3347),
    ('divine01-chaewon-109z', 2893),
    ('divine01-chaewon-110z', 2631),
    ('divine01-chaewon-111z', 2672),
    ('divine01-chaewon-112z', 2735),
    ('divine01-chaewon-113z', 2616),
    ('divine01-chaewon-114z', 2632),
    ('divine01-chaewon-115z', 2736),
    ('divine01-chaewon-116z', 2741),
    ('divine01-chaewon-117z', 3562),
    ('divine01-chaewon-118z', 3377),
    ('divine01-chaewon-119z', 3460),
    ('divine01-chaewon-120z', 3446),
    ('divine01-chaewon-201z', 590),
    ('divine01-chaewon-202z', 534),
    ('divine01-chaewon-203z', 669),
    ('divine01-chaewon-204z', 668),
    ('divine01-chaewon-205z', 1102),
    ('divine01-chaewon-206z', 1118),
    ('divine01-chaewon-301a', 617),
    ('divine01-chaewon-302a', 655),
    ('divine01-chaewon-303a', 660),
    ('divine01-chaewon-304a', 626),
    ('divine01-chaewon-305a', 195),
    ('divine01-chaewon-306a', 216),
    ('divine01-chaewon-307a', 226),
    ('divine01-chaewon-308a', 217),
    ('divine01-chaewon-309a', 304),
    ('divine01-chaewon-309z', 1262),
    ('divine01-chaewon-310z', 385),
    ('divine01-chaewon-313z', 2718),
    ('divine01-chaewon-314z', 1016),
    ('divine01-chaewon-315z', 1021),
    ('divine01-chaewon-318z', 2256),
    ('divine01-chaewon-319z', 2316),
    ('divine01-chaewon-322a', 863),
    ('divine01-chaewon-324z', 1586),
    ('divine01-chaewon-325z', 1662),
    ('divine01-chaewon-326z', 1644),
    ('divine01-chaewon-329z', 1355),
    ('divine01-chaewon-330z', 3885),
    ('divine01-chaewon-338z', 1625),
    ('divine01-chaeyeon-101z', 4031),
    ('divine01-chaeyeon-102z', 2979),
    ('divine01-chaeyeon-103z', 3074),
    ('divine01-chaeyeon-104z', 3054),
    ('divine01-chaeyeon-105z', 3158),
    ('divine01-chaeyeon-106z', 3076),
    ('divine01-chaeyeon-107z', 3050),
    ('divine01-chaeyeon-108z', 3094),
    ('divine01-chaeyeon-109z', 2262),
    ('divine01-chaeyeon-110z', 2056),
    ('divine01-chaeyeon-111z', 1998),
    ('divine01-chaeyeon-112z', 2069),
    ('divine01-chaeyeon-113z', 2034),
    ('divine01-chaeyeon-114z', 2088),
    ('divine01-chaeyeon-115z', 2033),
    ('divine01-chaeyeon-116z', 2001),
    ('divine01-chaeyeon-117z', 2703),
    ('divine01-chaeyeon-118z', 2612),
    ('divine01-chaeyeon-119z', 2509),
    ('divine01-chaeyeon-120z', 2585),
    ('divine01-chaeyeon-201z', 464),
    ('divine01-chaeyeon-202z', 473),
    ('divine01-chaeyeon-206z', 789),
    ('divine01-chaeyeon-209z', 149),
    ('divine01-chaeyeon-301a', 532),
    ('divine01-chaeyeon-302a', 597),
    ('divine01-chaeyeon-303a', 603),
    ('divine01-chaeyeon-304a', 625),
    ('divine01-chaeyeon-306a', 244),
    ('divine01-chaeyeon-307a', 235),
    ('divine01-chaeyeon-308a', 209),
    ('divine01-chaeyeon-309a', 274),
    ('divine01-chaeyeon-309z', 1171),
    ('divine01-chaeyeon-310z', 374),
    ('divine01-chaeyeon-313z', 2605),
    ('divine01-chaeyeon-314z', 929),
    ('divine01-chaeyeon-315z', 997),
    ('divine01-chaeyeon-316z', 1119),
    ('divine01-chaeyeon-322a', 852),
    ('divine01-chaeyeon-324z', 635),
    ('divine01-chaeyeon-325z', 623),
    ('divine01-chaeyeon-326z', 655),
    ('divine01-chaeyeon-329z', 1317),
    ('divine01-chaeyeon-330z', 3657),
    ('divine01-chaeyeon-337z', 1897),
    ('divine01-chaeyeon-338z', 1540),
    ('divine01-dahyun-101z', 3575),
    ('divine01-dahyun-102z', 3144),
    ('divine01-dahyun-103z', 3175),
    ('divine01-dahyun-104z', 3093),
    ('divine01-dahyun-105z', 3281),
    ('divine01-dahyun-106z', 3049),
    ('divine01-dahyun-107z', 3106),
    ('divine01-dahyun-108z', 3054),
    ('divine01-dahyun-109z', 2097),
    ('divine01-dahyun-110z', 1995),
    ('divine01-dahyun-111z', 1991),
    ('divine01-dahyun-112z', 1989),
    ('divine01-dahyun-113z', 1989),
    ('divine01-dahyun-114z', 1985),
    ('divine01-dahyun-115z', 2010),
    ('divine01-dahyun-116z', 2000),
    ('divine01-dahyun-117z', 2575),
    ('divine01-dahyun-118z', 2416),
    ('divine01-dahyun-119z', 2369),
    ('divine01-dahyun-120z', 2328),
    ('divine01-dahyun-201z', 424),
    ('divine01-dahyun-202z', 468),
    ('divine01-dahyun-203z', 427),
    ('divine01-dahyun-205z', 690),
    ('divine01-dahyun-206z', 721),
    ('divine01-dahyun-301a', 642),
    ('divine01-dahyun-302a', 596),
    ('divine01-dahyun-303a', 556),
    ('divine01-dahyun-304a', 625),
    ('divine01-dahyun-305a', 236),
    ('divine01-dahyun-306a', 250),
    ('divine01-dahyun-307a', 239),
    ('divine01-dahyun-308a', 263),
    ('divine01-dahyun-309a', 313),
    ('divine01-dahyun-309z', 1122),
    ('divine01-dahyun-310z', 418),
    ('divine01-dahyun-313z', 2550),
    ('divine01-dahyun-314z', 989),
    ('divine01-dahyun-315z', 1013),
    ('divine01-dahyun-322a', 888),
    ('divine01-dahyun-324z', 658),
    ('divine01-dahyun-325z', 665),
    ('divine01-dahyun-326z', 643),
    ('divine01-dahyun-327z', 2146),
    ('divine01-dahyun-329z', 1291),
    ('divine01-dahyun-338z', 1553),
    ('divine01-hayeon-101z', 3341),
    ('divine01-hayeon-102z', 3120),
    ('divine01-hayeon-103z', 3096),
    ('divine01-hayeon-104z', 3069),
    ('divine01-hayeon-105z', 3073),
    ('divine01-hayeon-106z', 3154),
    ('divine01-hayeon-107z', 3079)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'divine01-hayeon-108z' THEN 3629
    WHEN 'divine01-hayeon-109z' THEN 2786
    WHEN 'divine01-hayeon-110z' THEN 2570
    WHEN 'divine01-hayeon-111z' THEN 2672
    WHEN 'divine01-hayeon-112z' THEN 2694
    WHEN 'divine01-hayeon-113z' THEN 2694
    WHEN 'divine01-hayeon-114z' THEN 2644
    WHEN 'divine01-hayeon-115z' THEN 2627
    WHEN 'divine01-hayeon-116z' THEN 2650
    WHEN 'divine01-hayeon-117z' THEN 3133
    WHEN 'divine01-hayeon-118z' THEN 3105
    WHEN 'divine01-hayeon-119z' THEN 3067
    WHEN 'divine01-hayeon-120z' THEN 3121
    WHEN 'divine01-hayeon-201z' THEN 498
    WHEN 'divine01-hayeon-202z' THEN 491
    WHEN 'divine01-hayeon-203z' THEN 546
    WHEN 'divine01-hayeon-204z' THEN 519
    WHEN 'divine01-hayeon-205z' THEN 893
    WHEN 'divine01-hayeon-206z' THEN 900
    WHEN 'divine01-hayeon-301a' THEN 650
    WHEN 'divine01-hayeon-302a' THEN 653
    WHEN 'divine01-hayeon-303a' THEN 669
    WHEN 'divine01-hayeon-304a' THEN 385
    WHEN 'divine01-hayeon-305a' THEN 200
    WHEN 'divine01-hayeon-306a' THEN 209
    WHEN 'divine01-hayeon-307a' THEN 214
    WHEN 'divine01-hayeon-308a' THEN 217
    WHEN 'divine01-hayeon-309a' THEN 334
    WHEN 'divine01-hayeon-309z' THEN 1262
    WHEN 'divine01-hayeon-310z' THEN 390
    WHEN 'divine01-hayeon-313z' THEN 2885
    WHEN 'divine01-hayeon-314z' THEN 862
    WHEN 'divine01-hayeon-315z' THEN 991
    WHEN 'divine01-hayeon-322a' THEN 946
    WHEN 'divine01-hayeon-324z' THEN 1033
    WHEN 'divine01-hayeon-325z' THEN 1028
    WHEN 'divine01-hayeon-326z' THEN 967
    WHEN 'divine01-hayeon-329z' THEN 1415
    WHEN 'divine01-hayeon-338z' THEN 1639
    WHEN 'divine01-hyerin-101z' THEN 4356
    WHEN 'divine01-hyerin-102z' THEN 3490
    WHEN 'divine01-hyerin-103z' THEN 3432
    WHEN 'divine01-hyerin-104z' THEN 3361
    WHEN 'divine01-hyerin-105z' THEN 3513
    WHEN 'divine01-hyerin-106z' THEN 3431
    WHEN 'divine01-hyerin-107z' THEN 3537
    WHEN 'divine01-hyerin-108z' THEN 3372
    WHEN 'divine01-hyerin-109z' THEN 2651
    WHEN 'divine01-hyerin-110z' THEN 2397
    WHEN 'divine01-hyerin-111z' THEN 2350
    WHEN 'divine01-hyerin-112z' THEN 2423
    WHEN 'divine01-hyerin-113z' THEN 2413
    WHEN 'divine01-hyerin-114z' THEN 2355
    WHEN 'divine01-hyerin-115z' THEN 2329
    WHEN 'divine01-hyerin-116z' THEN 2372
    WHEN 'divine01-hyerin-117z' THEN 3001
    WHEN 'divine01-hyerin-118z' THEN 2966
    WHEN 'divine01-hyerin-119z' THEN 2831
    WHEN 'divine01-hyerin-120z' THEN 2775
    WHEN 'divine01-hyerin-201z' THEN 455
    WHEN 'divine01-hyerin-202z' THEN 439
    WHEN 'divine01-hyerin-203z' THEN 471
    WHEN 'divine01-hyerin-204z' THEN 432
    WHEN 'divine01-hyerin-205z' THEN 712
    WHEN 'divine01-hyerin-206z' THEN 762
    WHEN 'divine01-hyerin-208z' THEN 140
    WHEN 'divine01-hyerin-301a' THEN 642
    WHEN 'divine01-hyerin-302a' THEN 582
    WHEN 'divine01-hyerin-303a' THEN 654
    WHEN 'divine01-hyerin-304a' THEN 659
    WHEN 'divine01-hyerin-305a' THEN 222
    WHEN 'divine01-hyerin-306a' THEN 244
    WHEN 'divine01-hyerin-307a' THEN 188
    WHEN 'divine01-hyerin-308a' THEN 205
    WHEN 'divine01-hyerin-309a' THEN 290
    WHEN 'divine01-hyerin-309z' THEN 1251
    WHEN 'divine01-hyerin-310z' THEN 410
    WHEN 'divine01-hyerin-313z' THEN 2763
    WHEN 'divine01-hyerin-314z' THEN 1675
    WHEN 'divine01-hyerin-315z' THEN 1267
    WHEN 'divine01-hyerin-322a' THEN 974
    WHEN 'divine01-hyerin-324z' THEN 558
    WHEN 'divine01-hyerin-325z' THEN 537
    WHEN 'divine01-hyerin-326z' THEN 545
    WHEN 'divine01-hyerin-327z' THEN 2466
    WHEN 'divine01-hyerin-328z' THEN 2608
    WHEN 'divine01-hyerin-329z' THEN 1465
    WHEN 'divine01-hyerin-331a' THEN 1314
    WHEN 'divine01-hyerin-332a' THEN 1015
    WHEN 'divine01-hyerin-334a' THEN 11215
    WHEN 'divine01-hyerin-336z' THEN 321
    WHEN 'divine01-hyerin-338z' THEN 1639
    WHEN 'divine01-hyerin-339z' THEN 215
    WHEN 'divine01-hyerin-340z' THEN 1162
    WHEN 'divine01-hyerin-341z' THEN 1319
    WHEN 'divine01-hyerin-342z' THEN 2682
    WHEN 'divine01-hyerin-343z' THEN 3521
    WHEN 'divine01-hyerin-401a' THEN 422
    WHEN 'divine01-jiwoo-101z' THEN 4452
    WHEN 'divine01-jiwoo-102z' THEN 3640
    WHEN 'divine01-jiwoo-103z' THEN 3653
    WHEN 'divine01-jiwoo-104z' THEN 3709
    WHEN 'divine01-jiwoo-105z' THEN 3589
    WHEN 'divine01-jiwoo-106z' THEN 3622
    WHEN 'divine01-jiwoo-107z' THEN 3596
    WHEN 'divine01-jiwoo-108z' THEN 3655
    WHEN 'divine01-jiwoo-109z' THEN 2870
    WHEN 'divine01-jiwoo-110z' THEN 2616
    WHEN 'divine01-jiwoo-111z' THEN 2592
    WHEN 'divine01-jiwoo-112z' THEN 2674
    WHEN 'divine01-jiwoo-113z' THEN 2648
    WHEN 'divine01-jiwoo-114z' THEN 2653
    WHEN 'divine01-jiwoo-115z' THEN 2547
    WHEN 'divine01-jiwoo-116z' THEN 2595
    WHEN 'divine01-jiwoo-117z' THEN 3745
    WHEN 'divine01-jiwoo-118z' THEN 3657
    WHEN 'divine01-jiwoo-119z' THEN 3622
    WHEN 'divine01-jiwoo-120z' THEN 3505
    WHEN 'divine01-jiwoo-201z' THEN 540
    WHEN 'divine01-jiwoo-202z' THEN 512
    WHEN 'divine01-jiwoo-203z' THEN 507
    WHEN 'divine01-jiwoo-204z' THEN 496
    WHEN 'divine01-jiwoo-205z' THEN 1016
    WHEN 'divine01-jiwoo-206z' THEN 1089
    WHEN 'divine01-jiwoo-301a' THEN 614
    WHEN 'divine01-jiwoo-302a' THEN 633
    WHEN 'divine01-jiwoo-303a' THEN 568
    WHEN 'divine01-jiwoo-304a' THEN 597
    WHEN 'divine01-jiwoo-306a' THEN 189
    WHEN 'divine01-jiwoo-307a' THEN 244
    WHEN 'divine01-jiwoo-308a' THEN 277
    WHEN 'divine01-jiwoo-309a' THEN 326
    WHEN 'divine01-jiwoo-309z' THEN 1133
    WHEN 'divine01-jiwoo-310z' THEN 415
    WHEN 'divine01-jiwoo-313z' THEN 2768
    WHEN 'divine01-jiwoo-314z' THEN 965
    WHEN 'divine01-jiwoo-315z' THEN 1239
    WHEN 'divine01-jiwoo-316z' THEN 1531
    WHEN 'divine01-jiwoo-322a' THEN 844
    WHEN 'divine01-jiwoo-324z' THEN 903
    WHEN 'divine01-jiwoo-325z' THEN 922
    WHEN 'divine01-jiwoo-326z' THEN 933
    WHEN 'divine01-jiwoo-329z' THEN 1358
    WHEN 'divine01-jiwoo-330z' THEN 5474
    WHEN 'divine01-jiwoo-333z' THEN 651
    WHEN 'divine01-jiwoo-335z' THEN 2083
    WHEN 'divine01-jiwoo-337z' THEN 2006
    WHEN 'divine01-jiwoo-338z' THEN 1665
    WHEN 'divine01-jiyeon-101z' THEN 4792
    WHEN 'divine01-jiyeon-102z' THEN 4133
    WHEN 'divine01-jiyeon-103z' THEN 4122
    WHEN 'divine01-jiyeon-104z' THEN 4064
    WHEN 'divine01-jiyeon-105z' THEN 4078
    WHEN 'divine01-jiyeon-106z' THEN 4035
    WHEN 'divine01-jiyeon-107z' THEN 4194
    WHEN 'divine01-jiyeon-108z' THEN 4061
    WHEN 'divine01-jiyeon-109z' THEN 2837
    WHEN 'divine01-jiyeon-110z' THEN 2638
    WHEN 'divine01-jiyeon-111z' THEN 2515
    WHEN 'divine01-jiyeon-112z' THEN 2588
    WHEN 'divine01-jiyeon-113z' THEN 2644
    WHEN 'divine01-jiyeon-114z' THEN 2663
    WHEN 'divine01-jiyeon-115z' THEN 2605
    WHEN 'divine01-jiyeon-116z' THEN 2593
    WHEN 'divine01-jiyeon-117z' THEN 3310
    WHEN 'divine01-jiyeon-118z' THEN 3080
    WHEN 'divine01-jiyeon-119z' THEN 3065
    WHEN 'divine01-jiyeon-120z' THEN 3165
    WHEN 'divine01-jiyeon-201z' THEN 627
    WHEN 'divine01-jiyeon-203z' THEN 545
    WHEN 'divine01-jiyeon-204z' THEN 530
    WHEN 'divine01-jiyeon-205z' THEN 863
    WHEN 'divine01-jiyeon-206z' THEN 833
    WHEN 'divine01-jiyeon-301a' THEN 659
    WHEN 'divine01-jiyeon-302a' THEN 650
    WHEN 'divine01-jiyeon-303a' THEN 679
    WHEN 'divine01-jiyeon-304a' THEN 628
    WHEN 'divine01-jiyeon-305a' THEN 216
    WHEN 'divine01-jiyeon-306a' THEN 206
    WHEN 'divine01-jiyeon-308a' THEN 217
    WHEN 'divine01-jiyeon-309a' THEN 309
    WHEN 'divine01-jiyeon-309z' THEN 1198
    WHEN 'divine01-jiyeon-310z' THEN 381
    WHEN 'divine01-jiyeon-313z' THEN 2887
    WHEN 'divine01-jiyeon-314z' THEN 984
    WHEN 'divine01-jiyeon-315z' THEN 1234
    WHEN 'divine01-jiyeon-318z' THEN 2263
    WHEN 'divine01-jiyeon-319z' THEN 2304
    WHEN 'divine01-jiyeon-322a' THEN 947
    WHEN 'divine01-jiyeon-324z' THEN 1186
    WHEN 'divine01-jiyeon-325z' THEN 1259
    WHEN 'divine01-jiyeon-326z' THEN 1217
    WHEN 'divine01-jiyeon-328z' THEN 2980
    WHEN 'divine01-jiyeon-329z' THEN 1361
    WHEN 'divine01-jiyeon-331a' THEN 1256
    WHEN 'divine01-jiyeon-332a' THEN 1296
    WHEN 'divine01-jiyeon-334a' THEN 9620
    WHEN 'divine01-jiyeon-338z' THEN 1593
    WHEN 'divine01-jiyeon-339z' THEN 214
    WHEN 'divine01-jiyeon-340z' THEN 1155
    WHEN 'divine01-jiyeon-341z' THEN 1363
    WHEN 'divine01-jiyeon-343z' THEN 3521
    WHEN 'divine01-joobin-101z' THEN 3718
    WHEN 'divine01-joobin-102z' THEN 3494
    WHEN 'divine01-joobin-103z' THEN 3513
    WHEN 'divine01-joobin-104z' THEN 3592
    WHEN 'divine01-joobin-105z' THEN 3456
    WHEN 'divine01-joobin-106z' THEN 3493
    WHEN 'divine01-joobin-107z' THEN 3396
    WHEN 'divine01-joobin-108z' THEN 3491
    WHEN 'divine01-joobin-109z' THEN 2313
    WHEN 'divine01-joobin-110z' THEN 2308
    WHEN 'divine01-joobin-111z' THEN 2310
    WHEN 'divine01-joobin-112z' THEN 2179
    WHEN 'divine01-joobin-113z' THEN 2288
    WHEN 'divine01-joobin-114z' THEN 2258
    WHEN 'divine01-joobin-115z' THEN 2212
    WHEN 'divine01-joobin-116z' THEN 2232
    WHEN 'divine01-joobin-117z' THEN 2819
    WHEN 'divine01-joobin-118z' THEN 2766
    WHEN 'divine01-joobin-119z' THEN 2698
    WHEN 'divine01-joobin-120z' THEN 2713
    WHEN 'divine01-joobin-201z' THEN 456
    WHEN 'divine01-joobin-202z' THEN 433
    WHEN 'divine01-joobin-203z' THEN 355
    WHEN 'divine01-joobin-204z' THEN 394
    WHEN 'divine01-joobin-205z' THEN 707
    WHEN 'divine01-joobin-206z' THEN 713
    WHEN 'divine01-joobin-207z' THEN 50
    WHEN 'divine01-joobin-301a' THEN 627
    WHEN 'divine01-joobin-302a' THEN 535
    WHEN 'divine01-joobin-303a' THEN 579
    WHEN 'divine01-joobin-304a' THEN 510
    WHEN 'divine01-joobin-305a' THEN 143
    WHEN 'divine01-joobin-306a' THEN 168
    WHEN 'divine01-joobin-307a' THEN 262
    WHEN 'divine01-joobin-308a' THEN 179
    WHEN 'divine01-joobin-309a' THEN 293
    WHEN 'divine01-joobin-309z' THEN 1172
    WHEN 'divine01-joobin-310z' THEN 435
    WHEN 'divine01-joobin-313z' THEN 2808
    WHEN 'divine01-joobin-314z' THEN 987
    WHEN 'divine01-joobin-315z' THEN 1261
    WHEN 'divine01-joobin-322a' THEN 973
    WHEN 'divine01-joobin-324z' THEN 606
    WHEN 'divine01-joobin-325z' THEN 564
    WHEN 'divine01-joobin-326z' THEN 584
    WHEN 'divine01-joobin-329z' THEN 1379
    WHEN 'divine01-joobin-338z' THEN 1591
    WHEN 'divine01-kaede-101z' THEN 4068
    WHEN 'divine01-kaede-102z' THEN 3528
    WHEN 'divine01-kaede-103z' THEN 3515
    WHEN 'divine01-kaede-104z' THEN 3560
    WHEN 'divine01-kaede-105z' THEN 3562
    WHEN 'divine01-kaede-106z' THEN 3421
    WHEN 'divine01-kaede-107z' THEN 3471
    WHEN 'divine01-kaede-108z' THEN 3488
    WHEN 'divine01-kaede-109z' THEN 2496
    WHEN 'divine01-kaede-110z' THEN 2393
    WHEN 'divine01-kaede-111z' THEN 2416
    WHEN 'divine01-kaede-112z' THEN 2354
    WHEN 'divine01-kaede-113z' THEN 2366
    WHEN 'divine01-kaede-114z' THEN 2332
    WHEN 'divine01-kaede-115z' THEN 2339
    WHEN 'divine01-kaede-116z' THEN 2336
    WHEN 'divine01-kaede-117z' THEN 3001
    WHEN 'divine01-kaede-118z' THEN 2910
    WHEN 'divine01-kaede-119z' THEN 2914
    WHEN 'divine01-kaede-120z' THEN 3000
    WHEN 'divine01-kaede-202z' THEN 481
    WHEN 'divine01-kaede-203z' THEN 426
    WHEN 'divine01-kaede-204z' THEN 401
    WHEN 'divine01-kaede-205z' THEN 737
    WHEN 'divine01-kaede-206z' THEN 737
    WHEN 'divine01-kaede-301a' THEN 622
    WHEN 'divine01-kaede-302a' THEN 646
    WHEN 'divine01-kaede-303a' THEN 611
    WHEN 'divine01-kaede-304a' THEN 470
    WHEN 'divine01-kaede-306a' THEN 262
    WHEN 'divine01-kaede-307a' THEN 187
    WHEN 'divine01-kaede-308a' THEN 210
    WHEN 'divine01-kaede-309a' THEN 276
    WHEN 'divine01-kaede-309z' THEN 1208
    WHEN 'divine01-kaede-310z' THEN 400
    WHEN 'divine01-kaede-313z' THEN 2816
    WHEN 'divine01-kaede-314z' THEN 999
    WHEN 'divine01-kaede-315z' THEN 980
    WHEN 'divine01-kaede-316z' THEN 2876
    WHEN 'divine01-kaede-322a' THEN 827
    WHEN 'divine01-kaede-324z' THEN 750
    WHEN 'divine01-kaede-325z' THEN 788
    WHEN 'divine01-kaede-326z' THEN 802
    WHEN 'divine01-kaede-327z' THEN 2466
    WHEN 'divine01-kaede-328z' THEN 2866
    WHEN 'divine01-kaede-329z' THEN 1399
    WHEN 'divine01-kaede-331a' THEN 1067
    WHEN 'divine01-kaede-332a' THEN 903
    WHEN 'divine01-kaede-334a' THEN 10804
    WHEN 'divine01-kaede-338z' THEN 1560
    WHEN 'divine01-kaede-339z' THEN 212
    WHEN 'divine01-kaede-340z' THEN 1193
    WHEN 'divine01-kaede-341z' THEN 1412
    WHEN 'divine01-kaede-343z' THEN 3522
    WHEN 'divine01-kotone-101z' THEN 4311
    WHEN 'divine01-kotone-102z' THEN 3744
    WHEN 'divine01-kotone-103z' THEN 3696
    WHEN 'divine01-kotone-104z' THEN 3725
    WHEN 'divine01-kotone-105z' THEN 3782
    WHEN 'divine01-kotone-106z' THEN 3833
    WHEN 'divine01-kotone-107z' THEN 3817
    WHEN 'divine01-kotone-108z' THEN 3692
    WHEN 'divine01-kotone-109z' THEN 3026
    WHEN 'divine01-kotone-110z' THEN 2800
    WHEN 'divine01-kotone-111z' THEN 2802
    WHEN 'divine01-kotone-112z' THEN 2813
    WHEN 'divine01-kotone-113z' THEN 2780
    WHEN 'divine01-kotone-114z' THEN 2761
    WHEN 'divine01-kotone-115z' THEN 2851
    WHEN 'divine01-kotone-116z' THEN 2741
    WHEN 'divine01-kotone-117z' THEN 3624
    WHEN 'divine01-kotone-118z' THEN 3453
    WHEN 'divine01-kotone-119z' THEN 3550
    WHEN 'divine01-kotone-120z' THEN 3509
    WHEN 'divine01-kotone-201z' THEN 579
    WHEN 'divine01-kotone-202z' THEN 546
    WHEN 'divine01-kotone-203z' THEN 610
    WHEN 'divine01-kotone-205z' THEN 955
    WHEN 'divine01-kotone-206z' THEN 998
    WHEN 'divine01-kotone-207z' THEN 39
    WHEN 'divine01-kotone-301a' THEN 622
    WHEN 'divine01-kotone-302a' THEN 647
    WHEN 'divine01-kotone-303a' THEN 587
    WHEN 'divine01-kotone-304a' THEN 651
    WHEN 'divine01-kotone-306a' THEN 169
    WHEN 'divine01-kotone-307a' THEN 256
    WHEN 'divine01-kotone-308a' THEN 199
    WHEN 'divine01-kotone-309a' THEN 338
    WHEN 'divine01-kotone-309z' THEN 1206
    WHEN 'divine01-kotone-310z' THEN 397
    WHEN 'divine01-kotone-313z' THEN 2866
    WHEN 'divine01-kotone-314z' THEN 1605
    WHEN 'divine01-kotone-315z' THEN 1284
    WHEN 'divine01-kotone-322a' THEN 932
    WHEN 'divine01-kotone-324z' THEN 1140
    WHEN 'divine01-kotone-325z' THEN 1115
    WHEN 'divine01-kotone-326z' THEN 1076
    WHEN 'divine01-kotone-328z' THEN 2841
    WHEN 'divine01-kotone-329z' THEN 1465
    WHEN 'divine01-kotone-330z' THEN 5512
    WHEN 'divine01-kotone-331a' THEN 1091
    WHEN 'divine01-kotone-332a' THEN 1568
    WHEN 'divine01-kotone-334a' THEN 10737
    WHEN 'divine01-kotone-337z' THEN 2038
    WHEN 'divine01-kotone-338z' THEN 1696
    WHEN 'divine01-kotone-340z' THEN 1121
    WHEN 'divine01-kotone-341z' THEN 1318
    WHEN 'divine01-kotone-343z' THEN 3522
    WHEN 'divine01-lynn-101z' THEN 3736
    WHEN 'divine01-lynn-102z' THEN 3500
    WHEN 'divine01-lynn-103z' THEN 3659
    WHEN 'divine01-lynn-104z' THEN 3581
    WHEN 'divine01-lynn-105z' THEN 3615
    WHEN 'divine01-lynn-106z' THEN 3520
    WHEN 'divine01-lynn-107z' THEN 3581
    WHEN 'divine01-lynn-108z' THEN 3466
    WHEN 'divine01-lynn-109z' THEN 2612
    WHEN 'divine01-lynn-110z' THEN 2495
    WHEN 'divine01-lynn-111z' THEN 2495
    WHEN 'divine01-lynn-112z' THEN 2468
    WHEN 'divine01-lynn-113z' THEN 2401
    WHEN 'divine01-lynn-114z' THEN 2335
    WHEN 'divine01-lynn-115z' THEN 2384
    WHEN 'divine01-lynn-116z' THEN 2440
    WHEN 'divine01-lynn-117z' THEN 2641
    WHEN 'divine01-lynn-118z' THEN 2651
    WHEN 'divine01-lynn-119z' THEN 2596
    WHEN 'divine01-lynn-120z' THEN 2595
    WHEN 'divine01-lynn-201z' THEN 497
    WHEN 'divine01-lynn-203z' THEN 423
    WHEN 'divine01-lynn-204z' THEN 452
    WHEN 'divine01-lynn-205z' THEN 665
    WHEN 'divine01-lynn-206z' THEN 622
    WHEN 'divine01-lynn-301a' THEN 553
    WHEN 'divine01-lynn-302a' THEN 618
    WHEN 'divine01-lynn-303a' THEN 606
    WHEN 'divine01-lynn-304a' THEN 543
    WHEN 'divine01-lynn-305a' THEN 132
    WHEN 'divine01-lynn-306a' THEN 177
    WHEN 'divine01-lynn-307a' THEN 235
    WHEN 'divine01-lynn-308a' THEN 172
    WHEN 'divine01-lynn-309a' THEN 261
    WHEN 'divine01-lynn-309z' THEN 1188
    WHEN 'divine01-lynn-310z' THEN 393
    WHEN 'divine01-lynn-313z' THEN 2460
    WHEN 'divine01-lynn-314z' THEN 860
    WHEN 'divine01-lynn-315z' THEN 1242
    WHEN 'divine01-lynn-322a' THEN 892
    WHEN 'divine01-lynn-324z' THEN 844
    WHEN 'divine01-lynn-325z' THEN 808
    WHEN 'divine01-lynn-326z' THEN 788
    WHEN 'divine01-lynn-328z' THEN 2833
    WHEN 'divine01-lynn-329z' THEN 1397
    WHEN 'divine01-lynn-331a' THEN 1232
    WHEN 'divine01-lynn-332a' THEN 971
    WHEN 'divine01-lynn-334a' THEN 11043
    WHEN 'divine01-lynn-338z' THEN 1663
    WHEN 'divine01-lynn-339z' THEN 213
    WHEN 'divine01-lynn-340z' THEN 1164
    WHEN 'divine01-lynn-341z' THEN 1360
    WHEN 'divine01-lynn-343z' THEN 3518
    WHEN 'divine01-mayu-101z' THEN 4755
    WHEN 'divine01-mayu-102z' THEN 3499
    WHEN 'divine01-mayu-103z' THEN 3510
    WHEN 'divine01-mayu-104z' THEN 3494
    WHEN 'divine01-mayu-105z' THEN 3499
    WHEN 'divine01-mayu-106z' THEN 3478
    WHEN 'divine01-mayu-107z' THEN 3541
    WHEN 'divine01-mayu-108z' THEN 3515
    WHEN 'divine01-mayu-109z' THEN 2663
    WHEN 'divine01-mayu-110z' THEN 2289
    WHEN 'divine01-mayu-111z' THEN 2254
    WHEN 'divine01-mayu-112z' THEN 2132
    WHEN 'divine01-mayu-113z' THEN 2133
    WHEN 'divine01-mayu-114z' THEN 2255
    WHEN 'divine01-mayu-115z' THEN 2289
    WHEN 'divine01-mayu-116z' THEN 2227
    WHEN 'divine01-mayu-117z' THEN 3142
    WHEN 'divine01-mayu-118z' THEN 2874
    WHEN 'divine01-mayu-119z' THEN 2903
    WHEN 'divine01-mayu-120z' THEN 2966
    WHEN 'divine01-mayu-201z' THEN 429
    WHEN 'divine01-mayu-202z' THEN 438
    WHEN 'divine01-mayu-203z' THEN 382
    WHEN 'divine01-mayu-204z' THEN 415
    WHEN 'divine01-mayu-205z' THEN 779
    WHEN 'divine01-mayu-206z' THEN 773
    WHEN 'divine01-mayu-301a' THEN 650
    WHEN 'divine01-mayu-302a' THEN 598
    WHEN 'divine01-mayu-303a' THEN 561
    WHEN 'divine01-mayu-304a' THEN 548
    WHEN 'divine01-mayu-306a' THEN 255
    WHEN 'divine01-mayu-307a' THEN 229
    WHEN 'divine01-mayu-308a' THEN 127
    WHEN 'divine01-mayu-309a' THEN 299
    WHEN 'divine01-mayu-309z' THEN 1174
    WHEN 'divine01-mayu-310z' THEN 384
    WHEN 'divine01-mayu-313z' THEN 2523
    WHEN 'divine01-mayu-314z' THEN 1534
    WHEN 'divine01-mayu-315z' THEN 1049
    WHEN 'divine01-mayu-320z' THEN 1656
    WHEN 'divine01-mayu-321z' THEN 1681
    WHEN 'divine01-mayu-322a' THEN 987
    WHEN 'divine01-mayu-323z' THEN 1700
    WHEN 'divine01-mayu-324z' THEN 781
    WHEN 'divine01-mayu-325z' THEN 746
    WHEN 'divine01-mayu-326z' THEN 768
    WHEN 'divine01-mayu-329z' THEN 1384
    WHEN 'divine01-mayu-330z' THEN 5516
    WHEN 'divine01-mayu-337z' THEN 1963
    WHEN 'divine01-mayu-338z' THEN 1678
    WHEN 'divine01-nakyoung-101z' THEN 5517
    WHEN 'divine01-nakyoung-102z' THEN 3744
    WHEN 'divine01-nakyoung-103z' THEN 3769
    WHEN 'divine01-nakyoung-104z' THEN 3745
    WHEN 'divine01-nakyoung-105z' THEN 3724
    WHEN 'divine01-nakyoung-106z' THEN 3821
    WHEN 'divine01-nakyoung-107z' THEN 3775
    WHEN 'divine01-nakyoung-108z' THEN 3850
    WHEN 'divine01-nakyoung-109z' THEN 3560
    WHEN 'divine01-nakyoung-110z' THEN 3331
    WHEN 'divine01-nakyoung-111z' THEN 3314
    WHEN 'divine01-nakyoung-112z' THEN 3322
    WHEN 'divine01-nakyoung-113z' THEN 3351
    WHEN 'divine01-nakyoung-114z' THEN 3292
    WHEN 'divine01-nakyoung-115z' THEN 3363
    WHEN 'divine01-nakyoung-116z' THEN 3280
    WHEN 'divine01-nakyoung-117z' THEN 4827
    WHEN 'divine01-nakyoung-118z' THEN 4475
    WHEN 'divine01-nakyoung-119z' THEN 4495
    WHEN 'divine01-nakyoung-120z' THEN 4321
    WHEN 'divine01-nakyoung-201z' THEN 574
    WHEN 'divine01-nakyoung-202z' THEN 607
    WHEN 'divine01-nakyoung-205z' THEN 1426
    WHEN 'divine01-nakyoung-206z' THEN 1450
    WHEN 'divine01-nakyoung-301a' THEN 639
    WHEN 'divine01-nakyoung-302a' THEN 608
    WHEN 'divine01-nakyoung-303a' THEN 684
    WHEN 'divine01-nakyoung-304a' THEN 644
    WHEN 'divine01-nakyoung-305a' THEN 204
    WHEN 'divine01-nakyoung-307a' THEN 244
    WHEN 'divine01-nakyoung-309a' THEN 361
    WHEN 'divine01-nakyoung-309z' THEN 1204
    WHEN 'divine01-nakyoung-310z' THEN 379
    WHEN 'divine01-nakyoung-313z' THEN 2482
    WHEN 'divine01-nakyoung-314z' THEN 1675
    WHEN 'divine01-nakyoung-315z' THEN 1262
    WHEN 'divine01-nakyoung-316z' THEN 2853
    WHEN 'divine01-nakyoung-322a' THEN 1029
    WHEN 'divine01-nakyoung-324z' THEN 1848
    WHEN 'divine01-nakyoung-325z' THEN 1815
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('divine01-hayeon-108z', 3259),
    ('divine01-hayeon-109z', 2451),
    ('divine01-hayeon-110z', 2191),
    ('divine01-hayeon-111z', 2313),
    ('divine01-hayeon-112z', 2317),
    ('divine01-hayeon-113z', 2348),
    ('divine01-hayeon-114z', 2313),
    ('divine01-hayeon-115z', 2279),
    ('divine01-hayeon-116z', 2298),
    ('divine01-hayeon-117z', 2780),
    ('divine01-hayeon-118z', 2742),
    ('divine01-hayeon-119z', 2735),
    ('divine01-hayeon-120z', 2803),
    ('divine01-hayeon-201z', 496),
    ('divine01-hayeon-202z', 490),
    ('divine01-hayeon-203z', 545),
    ('divine01-hayeon-204z', 518),
    ('divine01-hayeon-205z', 888),
    ('divine01-hayeon-206z', 895),
    ('divine01-hayeon-301a', 625),
    ('divine01-hayeon-302a', 634),
    ('divine01-hayeon-303a', 651),
    ('divine01-hayeon-304a', 377),
    ('divine01-hayeon-305a', 197),
    ('divine01-hayeon-306a', 206),
    ('divine01-hayeon-307a', 212),
    ('divine01-hayeon-308a', 215),
    ('divine01-hayeon-309a', 328),
    ('divine01-hayeon-309z', 1226),
    ('divine01-hayeon-310z', 371),
    ('divine01-hayeon-313z', 2659),
    ('divine01-hayeon-314z', 853),
    ('divine01-hayeon-315z', 980),
    ('divine01-hayeon-322a', 924),
    ('divine01-hayeon-324z', 998),
    ('divine01-hayeon-325z', 995),
    ('divine01-hayeon-326z', 954),
    ('divine01-hayeon-329z', 1342),
    ('divine01-hayeon-338z', 1580),
    ('divine01-hyerin-101z', 3953),
    ('divine01-hyerin-102z', 3086),
    ('divine01-hyerin-103z', 2996),
    ('divine01-hyerin-104z', 2953),
    ('divine01-hyerin-105z', 3072),
    ('divine01-hyerin-106z', 3015),
    ('divine01-hyerin-107z', 3112),
    ('divine01-hyerin-108z', 2932),
    ('divine01-hyerin-109z', 2245),
    ('divine01-hyerin-110z', 1965),
    ('divine01-hyerin-111z', 1974),
    ('divine01-hyerin-112z', 2017),
    ('divine01-hyerin-113z', 1988),
    ('divine01-hyerin-114z', 1973),
    ('divine01-hyerin-115z', 1942),
    ('divine01-hyerin-116z', 1930),
    ('divine01-hyerin-117z', 2624),
    ('divine01-hyerin-118z', 2555),
    ('divine01-hyerin-119z', 2450),
    ('divine01-hyerin-120z', 2377),
    ('divine01-hyerin-201z', 452),
    ('divine01-hyerin-202z', 434),
    ('divine01-hyerin-203z', 467),
    ('divine01-hyerin-204z', 431),
    ('divine01-hyerin-205z', 705),
    ('divine01-hyerin-206z', 758),
    ('divine01-hyerin-208z', 138),
    ('divine01-hyerin-301a', 602),
    ('divine01-hyerin-302a', 555),
    ('divine01-hyerin-303a', 617),
    ('divine01-hyerin-304a', 627),
    ('divine01-hyerin-305a', 218),
    ('divine01-hyerin-306a', 243),
    ('divine01-hyerin-307a', 180),
    ('divine01-hyerin-308a', 200),
    ('divine01-hyerin-309a', 284),
    ('divine01-hyerin-309z', 1194),
    ('divine01-hyerin-310z', 381),
    ('divine01-hyerin-313z', 2474),
    ('divine01-hyerin-314z', 1562),
    ('divine01-hyerin-315z', 1198),
    ('divine01-hyerin-322a', 884),
    ('divine01-hyerin-324z', 549),
    ('divine01-hyerin-325z', 534),
    ('divine01-hyerin-326z', 539),
    ('divine01-hyerin-327z', 2264),
    ('divine01-hyerin-328z', 1956),
    ('divine01-hyerin-329z', 1346),
    ('divine01-hyerin-331a', 1187),
    ('divine01-hyerin-332a', 925),
    ('divine01-hyerin-334a', 8775),
    ('divine01-hyerin-336z', 320),
    ('divine01-hyerin-338z', 1543),
    ('divine01-hyerin-339z', 214),
    ('divine01-hyerin-340z', 1060),
    ('divine01-hyerin-341z', 1198),
    ('divine01-hyerin-342z', 2328),
    ('divine01-hyerin-343z', 2625),
    ('divine01-hyerin-401a', 413),
    ('divine01-jiwoo-101z', 4045),
    ('divine01-jiwoo-102z', 3262),
    ('divine01-jiwoo-103z', 3257),
    ('divine01-jiwoo-104z', 3295),
    ('divine01-jiwoo-105z', 3197),
    ('divine01-jiwoo-106z', 3231),
    ('divine01-jiwoo-107z', 3180),
    ('divine01-jiwoo-108z', 3249),
    ('divine01-jiwoo-109z', 2506),
    ('divine01-jiwoo-110z', 2237),
    ('divine01-jiwoo-111z', 2192),
    ('divine01-jiwoo-112z', 2318),
    ('divine01-jiwoo-113z', 2262),
    ('divine01-jiwoo-114z', 2270),
    ('divine01-jiwoo-115z', 2160),
    ('divine01-jiwoo-116z', 2231),
    ('divine01-jiwoo-117z', 3376),
    ('divine01-jiwoo-118z', 3239),
    ('divine01-jiwoo-119z', 3265),
    ('divine01-jiwoo-120z', 3160),
    ('divine01-jiwoo-201z', 538),
    ('divine01-jiwoo-202z', 511),
    ('divine01-jiwoo-203z', 504),
    ('divine01-jiwoo-204z', 495),
    ('divine01-jiwoo-205z', 1015),
    ('divine01-jiwoo-206z', 1087),
    ('divine01-jiwoo-301a', 598),
    ('divine01-jiwoo-302a', 612),
    ('divine01-jiwoo-303a', 543),
    ('divine01-jiwoo-304a', 568),
    ('divine01-jiwoo-306a', 188),
    ('divine01-jiwoo-307a', 242),
    ('divine01-jiwoo-308a', 271),
    ('divine01-jiwoo-309a', 324),
    ('divine01-jiwoo-309z', 1107),
    ('divine01-jiwoo-310z', 390),
    ('divine01-jiwoo-313z', 2529),
    ('divine01-jiwoo-314z', 949),
    ('divine01-jiwoo-315z', 1203),
    ('divine01-jiwoo-316z', 1471),
    ('divine01-jiwoo-322a', 803),
    ('divine01-jiwoo-324z', 880),
    ('divine01-jiwoo-325z', 906),
    ('divine01-jiwoo-326z', 912),
    ('divine01-jiwoo-329z', 1292),
    ('divine01-jiwoo-330z', 3706),
    ('divine01-jiwoo-333z', 647),
    ('divine01-jiwoo-335z', 2026),
    ('divine01-jiwoo-337z', 1895),
    ('divine01-jiwoo-338z', 1597),
    ('divine01-jiyeon-101z', 4434),
    ('divine01-jiyeon-102z', 3769),
    ('divine01-jiyeon-103z', 3792),
    ('divine01-jiyeon-104z', 3721),
    ('divine01-jiyeon-105z', 3700),
    ('divine01-jiyeon-106z', 3682),
    ('divine01-jiyeon-107z', 3791),
    ('divine01-jiyeon-108z', 3700),
    ('divine01-jiyeon-109z', 2484),
    ('divine01-jiyeon-110z', 2285),
    ('divine01-jiyeon-111z', 2221),
    ('divine01-jiyeon-112z', 2235),
    ('divine01-jiyeon-113z', 2298),
    ('divine01-jiyeon-114z', 2292),
    ('divine01-jiyeon-115z', 2277),
    ('divine01-jiyeon-116z', 2276),
    ('divine01-jiyeon-117z', 2921),
    ('divine01-jiyeon-118z', 2711),
    ('divine01-jiyeon-119z', 2747),
    ('divine01-jiyeon-120z', 2806),
    ('divine01-jiyeon-201z', 623),
    ('divine01-jiyeon-203z', 543),
    ('divine01-jiyeon-204z', 529),
    ('divine01-jiyeon-205z', 859),
    ('divine01-jiyeon-206z', 831),
    ('divine01-jiyeon-301a', 632),
    ('divine01-jiyeon-302a', 630),
    ('divine01-jiyeon-303a', 664),
    ('divine01-jiyeon-304a', 622),
    ('divine01-jiyeon-305a', 214),
    ('divine01-jiyeon-306a', 204),
    ('divine01-jiyeon-308a', 213),
    ('divine01-jiyeon-309a', 304),
    ('divine01-jiyeon-309z', 1156),
    ('divine01-jiyeon-310z', 370),
    ('divine01-jiyeon-313z', 2689),
    ('divine01-jiyeon-314z', 975),
    ('divine01-jiyeon-315z', 1210),
    ('divine01-jiyeon-318z', 2202),
    ('divine01-jiyeon-319z', 2254),
    ('divine01-jiyeon-322a', 924),
    ('divine01-jiyeon-324z', 1164),
    ('divine01-jiyeon-325z', 1222),
    ('divine01-jiyeon-326z', 1181),
    ('divine01-jiyeon-328z', 2368),
    ('divine01-jiyeon-329z', 1285),
    ('divine01-jiyeon-331a', 1206),
    ('divine01-jiyeon-332a', 1242),
    ('divine01-jiyeon-334a', 7904),
    ('divine01-jiyeon-338z', 1540),
    ('divine01-jiyeon-339z', 212),
    ('divine01-jiyeon-340z', 1098),
    ('divine01-jiyeon-341z', 1279),
    ('divine01-jiyeon-343z', 2835),
    ('divine01-joobin-101z', 3259),
    ('divine01-joobin-102z', 3112),
    ('divine01-joobin-103z', 3061),
    ('divine01-joobin-104z', 3136),
    ('divine01-joobin-105z', 3020),
    ('divine01-joobin-106z', 3063),
    ('divine01-joobin-107z', 2958),
    ('divine01-joobin-108z', 3059),
    ('divine01-joobin-109z', 1952),
    ('divine01-joobin-110z', 1914),
    ('divine01-joobin-111z', 1881),
    ('divine01-joobin-112z', 1796),
    ('divine01-joobin-113z', 1915),
    ('divine01-joobin-114z', 1862),
    ('divine01-joobin-115z', 1848),
    ('divine01-joobin-116z', 1853),
    ('divine01-joobin-117z', 2414),
    ('divine01-joobin-118z', 2346),
    ('divine01-joobin-119z', 2348),
    ('divine01-joobin-120z', 2321),
    ('divine01-joobin-201z', 452),
    ('divine01-joobin-202z', 429),
    ('divine01-joobin-203z', 353),
    ('divine01-joobin-204z', 393),
    ('divine01-joobin-205z', 699),
    ('divine01-joobin-206z', 710),
    ('divine01-joobin-207z', 48),
    ('divine01-joobin-301a', 603),
    ('divine01-joobin-302a', 506),
    ('divine01-joobin-303a', 548),
    ('divine01-joobin-304a', 479),
    ('divine01-joobin-305a', 140),
    ('divine01-joobin-306a', 167),
    ('divine01-joobin-307a', 254),
    ('divine01-joobin-308a', 175),
    ('divine01-joobin-309a', 284),
    ('divine01-joobin-309z', 1102),
    ('divine01-joobin-310z', 415),
    ('divine01-joobin-313z', 2433),
    ('divine01-joobin-314z', 946),
    ('divine01-joobin-315z', 1182),
    ('divine01-joobin-322a', 903),
    ('divine01-joobin-324z', 591),
    ('divine01-joobin-325z', 544),
    ('divine01-joobin-326z', 555),
    ('divine01-joobin-329z', 1218),
    ('divine01-joobin-338z', 1461),
    ('divine01-kaede-101z', 3662),
    ('divine01-kaede-102z', 3110),
    ('divine01-kaede-103z', 3127),
    ('divine01-kaede-104z', 3156),
    ('divine01-kaede-105z', 3190),
    ('divine01-kaede-106z', 3014),
    ('divine01-kaede-107z', 3071),
    ('divine01-kaede-108z', 3118),
    ('divine01-kaede-109z', 2128),
    ('divine01-kaede-110z', 2015),
    ('divine01-kaede-111z', 2002),
    ('divine01-kaede-112z', 1983),
    ('divine01-kaede-113z', 2014),
    ('divine01-kaede-114z', 1958),
    ('divine01-kaede-115z', 1951),
    ('divine01-kaede-116z', 1989),
    ('divine01-kaede-117z', 2625),
    ('divine01-kaede-118z', 2554),
    ('divine01-kaede-119z', 2543),
    ('divine01-kaede-120z', 2623),
    ('divine01-kaede-202z', 479),
    ('divine01-kaede-203z', 425),
    ('divine01-kaede-204z', 400),
    ('divine01-kaede-205z', 734),
    ('divine01-kaede-206z', 735),
    ('divine01-kaede-301a', 600),
    ('divine01-kaede-302a', 627),
    ('divine01-kaede-303a', 596),
    ('divine01-kaede-304a', 460),
    ('divine01-kaede-306a', 259),
    ('divine01-kaede-307a', 186),
    ('divine01-kaede-308a', 207),
    ('divine01-kaede-309a', 271),
    ('divine01-kaede-309z', 1157),
    ('divine01-kaede-310z', 376),
    ('divine01-kaede-313z', 2556),
    ('divine01-kaede-314z', 984),
    ('divine01-kaede-315z', 962),
    ('divine01-kaede-316z', 2690),
    ('divine01-kaede-322a', 798),
    ('divine01-kaede-324z', 730),
    ('divine01-kaede-325z', 764),
    ('divine01-kaede-326z', 782),
    ('divine01-kaede-327z', 2345),
    ('divine01-kaede-328z', 2210),
    ('divine01-kaede-329z', 1303),
    ('divine01-kaede-331a', 1028),
    ('divine01-kaede-332a', 843),
    ('divine01-kaede-334a', 8611),
    ('divine01-kaede-338z', 1488),
    ('divine01-kaede-339z', 211),
    ('divine01-kaede-340z', 1120),
    ('divine01-kaede-341z', 1312),
    ('divine01-kaede-343z', 2808),
    ('divine01-kotone-101z', 3927),
    ('divine01-kotone-102z', 3369),
    ('divine01-kotone-103z', 3343),
    ('divine01-kotone-104z', 3381),
    ('divine01-kotone-105z', 3416),
    ('divine01-kotone-106z', 3463),
    ('divine01-kotone-107z', 3466),
    ('divine01-kotone-108z', 3310),
    ('divine01-kotone-109z', 2695),
    ('divine01-kotone-110z', 2458),
    ('divine01-kotone-111z', 2441),
    ('divine01-kotone-112z', 2458),
    ('divine01-kotone-113z', 2429),
    ('divine01-kotone-114z', 2394),
    ('divine01-kotone-115z', 2498),
    ('divine01-kotone-116z', 2391),
    ('divine01-kotone-117z', 3244),
    ('divine01-kotone-118z', 3084),
    ('divine01-kotone-119z', 3216),
    ('divine01-kotone-120z', 3129),
    ('divine01-kotone-201z', 576),
    ('divine01-kotone-202z', 545),
    ('divine01-kotone-203z', 607),
    ('divine01-kotone-205z', 952),
    ('divine01-kotone-206z', 997),
    ('divine01-kotone-207z', 38),
    ('divine01-kotone-301a', 604),
    ('divine01-kotone-302a', 633),
    ('divine01-kotone-303a', 562),
    ('divine01-kotone-304a', 639),
    ('divine01-kotone-306a', 168),
    ('divine01-kotone-307a', 253),
    ('divine01-kotone-308a', 197),
    ('divine01-kotone-309a', 334),
    ('divine01-kotone-309z', 1197),
    ('divine01-kotone-310z', 382),
    ('divine01-kotone-313z', 2712),
    ('divine01-kotone-314z', 1569),
    ('divine01-kotone-315z', 1265),
    ('divine01-kotone-322a', 889),
    ('divine01-kotone-324z', 1098),
    ('divine01-kotone-325z', 1093),
    ('divine01-kotone-326z', 1064),
    ('divine01-kotone-328z', 2252),
    ('divine01-kotone-329z', 1387),
    ('divine01-kotone-330z', 3847),
    ('divine01-kotone-331a', 1057),
    ('divine01-kotone-332a', 1518),
    ('divine01-kotone-334a', 8842),
    ('divine01-kotone-337z', 1906),
    ('divine01-kotone-338z', 1640),
    ('divine01-kotone-340z', 1072),
    ('divine01-kotone-341z', 1271),
    ('divine01-kotone-343z', 2860),
    ('divine01-lynn-101z', 3328),
    ('divine01-lynn-102z', 3129),
    ('divine01-lynn-103z', 3233),
    ('divine01-lynn-104z', 3145),
    ('divine01-lynn-105z', 3236),
    ('divine01-lynn-106z', 3097),
    ('divine01-lynn-107z', 3140),
    ('divine01-lynn-108z', 3064),
    ('divine01-lynn-109z', 2222),
    ('divine01-lynn-110z', 2105),
    ('divine01-lynn-111z', 2078),
    ('divine01-lynn-112z', 2069),
    ('divine01-lynn-113z', 2035),
    ('divine01-lynn-114z', 1947),
    ('divine01-lynn-115z', 2008),
    ('divine01-lynn-116z', 2052),
    ('divine01-lynn-117z', 2290),
    ('divine01-lynn-118z', 2277),
    ('divine01-lynn-119z', 2197),
    ('divine01-lynn-120z', 2273),
    ('divine01-lynn-201z', 493),
    ('divine01-lynn-203z', 421),
    ('divine01-lynn-204z', 449),
    ('divine01-lynn-205z', 660),
    ('divine01-lynn-206z', 617),
    ('divine01-lynn-301a', 534),
    ('divine01-lynn-302a', 590),
    ('divine01-lynn-303a', 560),
    ('divine01-lynn-304a', 505),
    ('divine01-lynn-305a', 130),
    ('divine01-lynn-306a', 176),
    ('divine01-lynn-307a', 234),
    ('divine01-lynn-308a', 170),
    ('divine01-lynn-309a', 256),
    ('divine01-lynn-309z', 1131),
    ('divine01-lynn-310z', 376),
    ('divine01-lynn-313z', 2287),
    ('divine01-lynn-314z', 843),
    ('divine01-lynn-315z', 1207),
    ('divine01-lynn-322a', 829),
    ('divine01-lynn-324z', 810),
    ('divine01-lynn-325z', 785),
    ('divine01-lynn-326z', 773),
    ('divine01-lynn-328z', 2122),
    ('divine01-lynn-329z', 1304),
    ('divine01-lynn-331a', 1153),
    ('divine01-lynn-332a', 913),
    ('divine01-lynn-334a', 8901),
    ('divine01-lynn-338z', 1527),
    ('divine01-lynn-339z', 212),
    ('divine01-lynn-340z', 1067),
    ('divine01-lynn-341z', 1265),
    ('divine01-lynn-343z', 2658),
    ('divine01-mayu-101z', 4335),
    ('divine01-mayu-102z', 3106),
    ('divine01-mayu-103z', 3093),
    ('divine01-mayu-104z', 3083),
    ('divine01-mayu-105z', 3100),
    ('divine01-mayu-106z', 3058),
    ('divine01-mayu-107z', 3135),
    ('divine01-mayu-108z', 3090),
    ('divine01-mayu-109z', 2278),
    ('divine01-mayu-110z', 1896),
    ('divine01-mayu-111z', 1852),
    ('divine01-mayu-112z', 1781),
    ('divine01-mayu-113z', 1779),
    ('divine01-mayu-114z', 1865),
    ('divine01-mayu-115z', 1892),
    ('divine01-mayu-116z', 1874),
    ('divine01-mayu-117z', 2801),
    ('divine01-mayu-118z', 2531),
    ('divine01-mayu-119z', 2521),
    ('divine01-mayu-120z', 2559),
    ('divine01-mayu-201z', 424),
    ('divine01-mayu-202z', 435),
    ('divine01-mayu-203z', 378),
    ('divine01-mayu-204z', 413),
    ('divine01-mayu-205z', 773),
    ('divine01-mayu-206z', 770),
    ('divine01-mayu-301a', 634),
    ('divine01-mayu-302a', 574),
    ('divine01-mayu-303a', 528),
    ('divine01-mayu-304a', 529),
    ('divine01-mayu-306a', 251),
    ('divine01-mayu-307a', 227),
    ('divine01-mayu-308a', 126),
    ('divine01-mayu-309a', 296),
    ('divine01-mayu-309z', 1127),
    ('divine01-mayu-310z', 359),
    ('divine01-mayu-313z', 2298),
    ('divine01-mayu-314z', 1465),
    ('divine01-mayu-315z', 1024),
    ('divine01-mayu-320z', 1576),
    ('divine01-mayu-321z', 1600),
    ('divine01-mayu-322a', 925),
    ('divine01-mayu-323z', 1644),
    ('divine01-mayu-324z', 765),
    ('divine01-mayu-325z', 722),
    ('divine01-mayu-326z', 750),
    ('divine01-mayu-329z', 1287),
    ('divine01-mayu-330z', 3768),
    ('divine01-mayu-337z', 1817),
    ('divine01-mayu-338z', 1568),
    ('divine01-nakyoung-101z', 5153),
    ('divine01-nakyoung-102z', 3391),
    ('divine01-nakyoung-103z', 3428),
    ('divine01-nakyoung-104z', 3393),
    ('divine01-nakyoung-105z', 3401),
    ('divine01-nakyoung-106z', 3484),
    ('divine01-nakyoung-107z', 3456),
    ('divine01-nakyoung-108z', 3490),
    ('divine01-nakyoung-109z', 3244),
    ('divine01-nakyoung-110z', 3001),
    ('divine01-nakyoung-111z', 3010),
    ('divine01-nakyoung-112z', 2998),
    ('divine01-nakyoung-113z', 3057),
    ('divine01-nakyoung-114z', 2960),
    ('divine01-nakyoung-115z', 3050),
    ('divine01-nakyoung-116z', 2947),
    ('divine01-nakyoung-117z', 4456),
    ('divine01-nakyoung-118z', 4126),
    ('divine01-nakyoung-119z', 4191),
    ('divine01-nakyoung-120z', 4010),
    ('divine01-nakyoung-201z', 573),
    ('divine01-nakyoung-202z', 605),
    ('divine01-nakyoung-205z', 1423),
    ('divine01-nakyoung-206z', 1449),
    ('divine01-nakyoung-301a', 617),
    ('divine01-nakyoung-302a', 596),
    ('divine01-nakyoung-303a', 666),
    ('divine01-nakyoung-304a', 634),
    ('divine01-nakyoung-305a', 203),
    ('divine01-nakyoung-307a', 242),
    ('divine01-nakyoung-309a', 356),
    ('divine01-nakyoung-309z', 1192),
    ('divine01-nakyoung-310z', 366),
    ('divine01-nakyoung-313z', 2384),
    ('divine01-nakyoung-314z', 1652),
    ('divine01-nakyoung-315z', 1247),
    ('divine01-nakyoung-316z', 2685),
    ('divine01-nakyoung-322a', 1005),
    ('divine01-nakyoung-324z', 1809),
    ('divine01-nakyoung-325z', 1776)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'divine01-nakyoung-326z' THEN 1723
    WHEN 'divine01-nakyoung-328z' THEN 2673
    WHEN 'divine01-nakyoung-329z' THEN 1318
    WHEN 'divine01-nakyoung-331a' THEN 1245
    WHEN 'divine01-nakyoung-332a' THEN 1243
    WHEN 'divine01-nakyoung-334a' THEN 10067
    WHEN 'divine01-nakyoung-337z' THEN 2112
    WHEN 'divine01-nakyoung-338z' THEN 1587
    WHEN 'divine01-nakyoung-339z' THEN 214
    WHEN 'divine01-nakyoung-340z' THEN 1121
    WHEN 'divine01-nakyoung-341z' THEN 1442
    WHEN 'divine01-nakyoung-342z' THEN 2576
    WHEN 'divine01-nakyoung-343z' THEN 3520
    WHEN 'divine01-nien-101z' THEN 4758
    WHEN 'divine01-nien-102z' THEN 3624
    WHEN 'divine01-nien-103z' THEN 3574
    WHEN 'divine01-nien-104z' THEN 3613
    WHEN 'divine01-nien-105z' THEN 3594
    WHEN 'divine01-nien-106z' THEN 3511
    WHEN 'divine01-nien-107z' THEN 3558
    WHEN 'divine01-nien-108z' THEN 3537
    WHEN 'divine01-nien-109z' THEN 2933
    WHEN 'divine01-nien-110z' THEN 2530
    WHEN 'divine01-nien-111z' THEN 2374
    WHEN 'divine01-nien-112z' THEN 2409
    WHEN 'divine01-nien-113z' THEN 2500
    WHEN 'divine01-nien-114z' THEN 2468
    WHEN 'divine01-nien-115z' THEN 2518
    WHEN 'divine01-nien-116z' THEN 2463
    WHEN 'divine01-nien-117z' THEN 3332
    WHEN 'divine01-nien-118z' THEN 3171
    WHEN 'divine01-nien-119z' THEN 3134
    WHEN 'divine01-nien-120z' THEN 3140
    WHEN 'divine01-nien-201z' THEN 528
    WHEN 'divine01-nien-202z' THEN 446
    WHEN 'divine01-nien-203z' THEN 501
    WHEN 'divine01-nien-204z' THEN 458
    WHEN 'divine01-nien-205z' THEN 856
    WHEN 'divine01-nien-206z' THEN 815
    WHEN 'divine01-nien-301a' THEN 631
    WHEN 'divine01-nien-302a' THEN 635
    WHEN 'divine01-nien-303a' THEN 553
    WHEN 'divine01-nien-304a' THEN 566
    WHEN 'divine01-nien-305a' THEN 169
    WHEN 'divine01-nien-307a' THEN 235
    WHEN 'divine01-nien-308a' THEN 261
    WHEN 'divine01-nien-309a' THEN 322
    WHEN 'divine01-nien-309z' THEN 1238
    WHEN 'divine01-nien-310z' THEN 406
    WHEN 'divine01-nien-313z' THEN 2403
    WHEN 'divine01-nien-314z' THEN 1519
    WHEN 'divine01-nien-315z' THEN 1261
    WHEN 'divine01-nien-322a' THEN 876
    WHEN 'divine01-nien-324z' THEN 1008
    WHEN 'divine01-nien-325z' THEN 1052
    WHEN 'divine01-nien-326z' THEN 1022
    WHEN 'divine01-nien-327z' THEN 2399
    WHEN 'divine01-nien-328z' THEN 2850
    WHEN 'divine01-nien-329z' THEN 1406
    WHEN 'divine01-nien-331a' THEN 906
    WHEN 'divine01-nien-332a' THEN 971
    WHEN 'divine01-nien-334a' THEN 12715
    WHEN 'divine01-nien-338z' THEN 1594
    WHEN 'divine01-nien-340z' THEN 1115
    WHEN 'divine01-nien-341z' THEN 1363
    WHEN 'divine01-nien-343z' THEN 3521
    WHEN 'divine01-seoah-101z' THEN 4298
    WHEN 'divine01-seoah-102z' THEN 3596
    WHEN 'divine01-seoah-103z' THEN 3664
    WHEN 'divine01-seoah-104z' THEN 3610
    WHEN 'divine01-seoah-105z' THEN 3699
    WHEN 'divine01-seoah-106z' THEN 3632
    WHEN 'divine01-seoah-107z' THEN 3683
    WHEN 'divine01-seoah-108z' THEN 3676
    WHEN 'divine01-seoah-109z' THEN 2690
    WHEN 'divine01-seoah-110z' THEN 2522
    WHEN 'divine01-seoah-111z' THEN 2445
    WHEN 'divine01-seoah-112z' THEN 2568
    WHEN 'divine01-seoah-113z' THEN 2517
    WHEN 'divine01-seoah-114z' THEN 2501
    WHEN 'divine01-seoah-115z' THEN 2543
    WHEN 'divine01-seoah-116z' THEN 2491
    WHEN 'divine01-seoah-117z' THEN 3012
    WHEN 'divine01-seoah-118z' THEN 2860
    WHEN 'divine01-seoah-119z' THEN 2853
    WHEN 'divine01-seoah-120z' THEN 2855
    WHEN 'divine01-seoah-202z' THEN 493
    WHEN 'divine01-seoah-203z' THEN 545
    WHEN 'divine01-seoah-204z' THEN 472
    WHEN 'divine01-seoah-205z' THEN 718
    WHEN 'divine01-seoah-206z' THEN 758
    WHEN 'divine01-seoah-301a' THEN 615
    WHEN 'divine01-seoah-302a' THEN 648
    WHEN 'divine01-seoah-303a' THEN 651
    WHEN 'divine01-seoah-304a' THEN 532
    WHEN 'divine01-seoah-306a' THEN 211
    WHEN 'divine01-seoah-307a' THEN 231
    WHEN 'divine01-seoah-308a' THEN 180
    WHEN 'divine01-seoah-309a' THEN 305
    WHEN 'divine01-seoah-309z' THEN 1208
    WHEN 'divine01-seoah-310z' THEN 399
    WHEN 'divine01-seoah-311z' THEN 139
    WHEN 'divine01-seoah-313z' THEN 2503
    WHEN 'divine01-seoah-314z' THEN 881
    WHEN 'divine01-seoah-315z' THEN 990
    WHEN 'divine01-seoah-318z' THEN 2306
    WHEN 'divine01-seoah-319z' THEN 2377
    WHEN 'divine01-seoah-322a' THEN 906
    WHEN 'divine01-seoah-324z' THEN 914
    WHEN 'divine01-seoah-325z' THEN 877
    WHEN 'divine01-seoah-326z' THEN 885
    WHEN 'divine01-seoah-329z' THEN 1351
    WHEN 'divine01-seoah-338z' THEN 1665
    WHEN 'divine01-seoyeon-101z' THEN 5333
    WHEN 'divine01-seoyeon-102z' THEN 4358
    WHEN 'divine01-seoyeon-103z' THEN 4415
    WHEN 'divine01-seoyeon-104z' THEN 4293
    WHEN 'divine01-seoyeon-105z' THEN 4323
    WHEN 'divine01-seoyeon-106z' THEN 4408
    WHEN 'divine01-seoyeon-107z' THEN 4347
    WHEN 'divine01-seoyeon-108z' THEN 4489
    WHEN 'divine01-seoyeon-109z' THEN 4180
    WHEN 'divine01-seoyeon-110z' THEN 3918
    WHEN 'divine01-seoyeon-111z' THEN 3864
    WHEN 'divine01-seoyeon-112z' THEN 3889
    WHEN 'divine01-seoyeon-113z' THEN 3863
    WHEN 'divine01-seoyeon-114z' THEN 3955
    WHEN 'divine01-seoyeon-115z' THEN 4019
    WHEN 'divine01-seoyeon-116z' THEN 3828
    WHEN 'divine01-seoyeon-117z' THEN 5501
    WHEN 'divine01-seoyeon-118z' THEN 5272
    WHEN 'divine01-seoyeon-119z' THEN 5337
    WHEN 'divine01-seoyeon-120z' THEN 5491
    WHEN 'divine01-seoyeon-202z' THEN 833
    WHEN 'divine01-seoyeon-204z' THEN 1001
    WHEN 'divine01-seoyeon-205z' THEN 1865
    WHEN 'divine01-seoyeon-206z' THEN 1793
    WHEN 'divine01-seoyeon-301a' THEN 682
    WHEN 'divine01-seoyeon-302a' THEN 662
    WHEN 'divine01-seoyeon-303a' THEN 642
    WHEN 'divine01-seoyeon-304a' THEN 641
    WHEN 'divine01-seoyeon-306a' THEN 271
    WHEN 'divine01-seoyeon-307a' THEN 240
    WHEN 'divine01-seoyeon-308a' THEN 255
    WHEN 'divine01-seoyeon-309a' THEN 261
    WHEN 'divine01-seoyeon-309z' THEN 1251
    WHEN 'divine01-seoyeon-310z' THEN 400
    WHEN 'divine01-seoyeon-313z' THEN 2590
    WHEN 'divine01-seoyeon-314z' THEN 1680
    WHEN 'divine01-seoyeon-315z' THEN 1032
    WHEN 'divine01-seoyeon-322a' THEN 849
    WHEN 'divine01-seoyeon-324z' THEN 2054
    WHEN 'divine01-seoyeon-325z' THEN 2131
    WHEN 'divine01-seoyeon-326z' THEN 2063
    WHEN 'divine01-seoyeon-327z' THEN 2370
    WHEN 'divine01-seoyeon-329z' THEN 1352
    WHEN 'divine01-seoyeon-335z' THEN 2695
    WHEN 'divine01-seoyeon-338z' THEN 1615
    WHEN 'divine01-shion-101z' THEN 3673
    WHEN 'divine01-shion-102z' THEN 3427
    WHEN 'divine01-shion-103z' THEN 3333
    WHEN 'divine01-shion-104z' THEN 3430
    WHEN 'divine01-shion-105z' THEN 3369
    WHEN 'divine01-shion-106z' THEN 3363
    WHEN 'divine01-shion-107z' THEN 3404
    WHEN 'divine01-shion-108z' THEN 3424
    WHEN 'divine01-shion-109z' THEN 2499
    WHEN 'divine01-shion-110z' THEN 2391
    WHEN 'divine01-shion-111z' THEN 2485
    WHEN 'divine01-shion-112z' THEN 2462
    WHEN 'divine01-shion-113z' THEN 2347
    WHEN 'divine01-shion-114z' THEN 2424
    WHEN 'divine01-shion-115z' THEN 2482
    WHEN 'divine01-shion-116z' THEN 2505
    WHEN 'divine01-shion-117z' THEN 2706
    WHEN 'divine01-shion-118z' THEN 2670
    WHEN 'divine01-shion-119z' THEN 2674
    WHEN 'divine01-shion-120z' THEN 2682
    WHEN 'divine01-shion-201z' THEN 436
    WHEN 'divine01-shion-202z' THEN 434
    WHEN 'divine01-shion-205z' THEN 698
    WHEN 'divine01-shion-206z' THEN 632
    WHEN 'divine01-shion-207z' THEN 62
    WHEN 'divine01-shion-301a' THEN 671
    WHEN 'divine01-shion-302a' THEN 630
    WHEN 'divine01-shion-303a' THEN 690
    WHEN 'divine01-shion-304a' THEN 460
    WHEN 'divine01-shion-305a' THEN 189
    WHEN 'divine01-shion-306a' THEN 177
    WHEN 'divine01-shion-307a' THEN 215
    WHEN 'divine01-shion-308a' THEN 205
    WHEN 'divine01-shion-309a' THEN 339
    WHEN 'divine01-shion-309z' THEN 1188
    WHEN 'divine01-shion-310z' THEN 391
    WHEN 'divine01-shion-311z' THEN 140
    WHEN 'divine01-shion-313z' THEN 2530
    WHEN 'divine01-shion-314z' THEN 1001
    WHEN 'divine01-shion-315z' THEN 995
    WHEN 'divine01-shion-322a' THEN 923
    WHEN 'divine01-shion-324z' THEN 929
    WHEN 'divine01-shion-325z' THEN 903
    WHEN 'divine01-shion-326z' THEN 932
    WHEN 'divine01-shion-329z' THEN 1390
    WHEN 'divine01-shion-330z' THEN 5504
    WHEN 'divine01-shion-338z' THEN 1645
    WHEN 'divine01-sohyun-101z' THEN 5159
    WHEN 'divine01-sohyun-102z' THEN 3753
    WHEN 'divine01-sohyun-103z' THEN 3873
    WHEN 'divine01-sohyun-104z' THEN 3730
    WHEN 'divine01-sohyun-105z' THEN 3744
    WHEN 'divine01-sohyun-106z' THEN 3738
    WHEN 'divine01-sohyun-107z' THEN 3940
    WHEN 'divine01-sohyun-108z' THEN 3729
    WHEN 'divine01-sohyun-109z' THEN 3255
    WHEN 'divine01-sohyun-110z' THEN 2982
    WHEN 'divine01-sohyun-111z' THEN 2938
    WHEN 'divine01-sohyun-112z' THEN 2931
    WHEN 'divine01-sohyun-113z' THEN 3000
    WHEN 'divine01-sohyun-114z' THEN 2969
    WHEN 'divine01-sohyun-115z' THEN 2934
    WHEN 'divine01-sohyun-116z' THEN 2972
    WHEN 'divine01-sohyun-117z' THEN 3804
    WHEN 'divine01-sohyun-118z' THEN 3623
    WHEN 'divine01-sohyun-119z' THEN 3653
    WHEN 'divine01-sohyun-120z' THEN 3569
    WHEN 'divine01-sohyun-201z' THEN 574
    WHEN 'divine01-sohyun-202z' THEN 547
    WHEN 'divine01-sohyun-203z' THEN 634
    WHEN 'divine01-sohyun-205z' THEN 1000
    WHEN 'divine01-sohyun-206z' THEN 1057
    WHEN 'divine01-sohyun-207z' THEN 41
    WHEN 'divine01-sohyun-301a' THEN 649
    WHEN 'divine01-sohyun-302a' THEN 632
    WHEN 'divine01-sohyun-303a' THEN 602
    WHEN 'divine01-sohyun-304a' THEN 567
    WHEN 'divine01-sohyun-305a' THEN 263
    WHEN 'divine01-sohyun-306a' THEN 179
    WHEN 'divine01-sohyun-307a' THEN 260
    WHEN 'divine01-sohyun-308a' THEN 196
    WHEN 'divine01-sohyun-309a' THEN 293
    WHEN 'divine01-sohyun-309z' THEN 1225
    WHEN 'divine01-sohyun-310z' THEN 401
    WHEN 'divine01-sohyun-313z' THEN 2483
    WHEN 'divine01-sohyun-314z' THEN 1517
    WHEN 'divine01-sohyun-315z' THEN 1269
    WHEN 'divine01-sohyun-322a' THEN 958
    WHEN 'divine01-sohyun-324z' THEN 1829
    WHEN 'divine01-sohyun-325z' THEN 1796
    WHEN 'divine01-sohyun-326z' THEN 1690
    WHEN 'divine01-sohyun-327z' THEN 2436
    WHEN 'divine01-sohyun-328z' THEN 2797
    WHEN 'divine01-sohyun-329z' THEN 1329
    WHEN 'divine01-sohyun-331a' THEN 1241
    WHEN 'divine01-sohyun-332a' THEN 1205
    WHEN 'divine01-sohyun-334a' THEN 11982
    WHEN 'divine01-sohyun-336z' THEN 341
    WHEN 'divine01-sohyun-338z' THEN 1685
    WHEN 'divine01-sohyun-339z' THEN 214
    WHEN 'divine01-sohyun-340z' THEN 1161
    WHEN 'divine01-sohyun-341z' THEN 1362
    WHEN 'divine01-sohyun-343z' THEN 3521
    WHEN 'divine01-soomin-101z' THEN 5322
    WHEN 'divine01-soomin-102z' THEN 3668
    WHEN 'divine01-soomin-103z' THEN 3583
    WHEN 'divine01-soomin-104z' THEN 3563
    WHEN 'divine01-soomin-105z' THEN 3613
    WHEN 'divine01-soomin-106z' THEN 3550
    WHEN 'divine01-soomin-107z' THEN 3577
    WHEN 'divine01-soomin-108z' THEN 3503
    WHEN 'divine01-soomin-109z' THEN 3125
    WHEN 'divine01-soomin-110z' THEN 2590
    WHEN 'divine01-soomin-111z' THEN 2617
    WHEN 'divine01-soomin-112z' THEN 2593
    WHEN 'divine01-soomin-113z' THEN 2633
    WHEN 'divine01-soomin-114z' THEN 2689
    WHEN 'divine01-soomin-115z' THEN 2623
    WHEN 'divine01-soomin-116z' THEN 2678
    WHEN 'divine01-soomin-117z' THEN 3494
    WHEN 'divine01-soomin-118z' THEN 3174
    WHEN 'divine01-soomin-119z' THEN 3172
    WHEN 'divine01-soomin-120z' THEN 3138
    WHEN 'divine01-soomin-201z' THEN 495
    WHEN 'divine01-soomin-202z' THEN 513
    WHEN 'divine01-soomin-204z' THEN 498
    WHEN 'divine01-soomin-205z' THEN 904
    WHEN 'divine01-soomin-206z' THEN 834
    WHEN 'divine01-soomin-301a' THEN 636
    WHEN 'divine01-soomin-302a' THEN 613
    WHEN 'divine01-soomin-303a' THEN 555
    WHEN 'divine01-soomin-304a' THEN 643
    WHEN 'divine01-soomin-305a' THEN 246
    WHEN 'divine01-soomin-307a' THEN 191
    WHEN 'divine01-soomin-309a' THEN 318
    WHEN 'divine01-soomin-309z' THEN 1246
    WHEN 'divine01-soomin-310z' THEN 383
    WHEN 'divine01-soomin-313z' THEN 2389
    WHEN 'divine01-soomin-314z' THEN 1619
    WHEN 'divine01-soomin-315z' THEN 1018
    WHEN 'divine01-soomin-316z' THEN 1846
    WHEN 'divine01-soomin-322a' THEN 875
    WHEN 'divine01-soomin-324z' THEN 789
    WHEN 'divine01-soomin-325z' THEN 807
    WHEN 'divine01-soomin-326z' THEN 849
    WHEN 'divine01-soomin-329z' THEN 1438
    WHEN 'divine01-soomin-330z' THEN 5545
    WHEN 'divine01-soomin-337z' THEN 2075
    WHEN 'divine01-soomin-338z' THEN 1596
    WHEN 'divine01-sullin-101z' THEN 4138
    WHEN 'divine01-sullin-102z' THEN 3722
    WHEN 'divine01-sullin-103z' THEN 3616
    WHEN 'divine01-sullin-104z' THEN 3561
    WHEN 'divine01-sullin-105z' THEN 3564
    WHEN 'divine01-sullin-106z' THEN 3554
    WHEN 'divine01-sullin-107z' THEN 3624
    WHEN 'divine01-sullin-108z' THEN 3733
    WHEN 'divine01-sullin-109z' THEN 2619
    WHEN 'divine01-sullin-110z' THEN 2300
    WHEN 'divine01-sullin-111z' THEN 2331
    WHEN 'divine01-sullin-112z' THEN 2261
    WHEN 'divine01-sullin-113z' THEN 2295
    WHEN 'divine01-sullin-114z' THEN 2282
    WHEN 'divine01-sullin-115z' THEN 2306
    WHEN 'divine01-sullin-116z' THEN 2241
    WHEN 'divine01-sullin-117z' THEN 2747
    WHEN 'divine01-sullin-118z' THEN 2573
    WHEN 'divine01-sullin-119z' THEN 2571
    WHEN 'divine01-sullin-120z' THEN 2530
    WHEN 'divine01-sullin-201z' THEN 481
    WHEN 'divine01-sullin-202z' THEN 515
    WHEN 'divine01-sullin-203z' THEN 457
    WHEN 'divine01-sullin-204z' THEN 394
    WHEN 'divine01-sullin-205z' THEN 615
    WHEN 'divine01-sullin-206z' THEN 651
    WHEN 'divine01-sullin-301a' THEN 633
    WHEN 'divine01-sullin-302a' THEN 644
    WHEN 'divine01-sullin-303a' THEN 676
    WHEN 'divine01-sullin-304a' THEN 288
    WHEN 'divine01-sullin-305a' THEN 212
    WHEN 'divine01-sullin-306a' THEN 178
    WHEN 'divine01-sullin-307a' THEN 182
    WHEN 'divine01-sullin-308a' THEN 209
    WHEN 'divine01-sullin-309a' THEN 302
    WHEN 'divine01-sullin-309z' THEN 1194
    WHEN 'divine01-sullin-310z' THEN 410
    WHEN 'divine01-sullin-313z' THEN 2398
    WHEN 'divine01-sullin-314z' THEN 871
    WHEN 'divine01-sullin-315z' THEN 1031
    WHEN 'divine01-sullin-318z' THEN 2256
    WHEN 'divine01-sullin-319z' THEN 2269
    WHEN 'divine01-sullin-322a' THEN 921
    WHEN 'divine01-sullin-324z' THEN 861
    WHEN 'divine01-sullin-325z' THEN 870
    WHEN 'divine01-sullin-326z' THEN 872
    WHEN 'divine01-sullin-329z' THEN 1427
    WHEN 'divine01-sullin-338z' THEN 1664
    WHEN 'divine01-xinyu-101z' THEN 5135
    WHEN 'divine01-xinyu-102z' THEN 3773
    WHEN 'divine01-xinyu-103z' THEN 3878
    WHEN 'divine01-xinyu-104z' THEN 3774
    WHEN 'divine01-xinyu-105z' THEN 3693
    WHEN 'divine01-xinyu-106z' THEN 3714
    WHEN 'divine01-xinyu-107z' THEN 3724
    WHEN 'divine01-xinyu-108z' THEN 3678
    WHEN 'divine01-xinyu-109z' THEN 3159
    WHEN 'divine01-xinyu-110z' THEN 2863
    WHEN 'divine01-xinyu-111z' THEN 2757
    WHEN 'divine01-xinyu-112z' THEN 2796
    WHEN 'divine01-xinyu-113z' THEN 2813
    WHEN 'divine01-xinyu-114z' THEN 2761
    WHEN 'divine01-xinyu-115z' THEN 2849
    WHEN 'divine01-xinyu-116z' THEN 2861
    WHEN 'divine01-xinyu-117z' THEN 3500
    WHEN 'divine01-xinyu-118z' THEN 3376
    WHEN 'divine01-xinyu-119z' THEN 3357
    WHEN 'divine01-xinyu-120z' THEN 3391
    WHEN 'divine01-xinyu-201z' THEN 519
    WHEN 'divine01-xinyu-202z' THEN 558
    WHEN 'divine01-xinyu-204z' THEN 573
    WHEN 'divine01-xinyu-205z' THEN 940
    WHEN 'divine01-xinyu-206z' THEN 901
    WHEN 'divine01-xinyu-301a' THEN 526
    WHEN 'divine01-xinyu-302a' THEN 583
    WHEN 'divine01-xinyu-303a' THEN 641
    WHEN 'divine01-xinyu-304a' THEN 586
    WHEN 'divine01-xinyu-305a' THEN 208
    WHEN 'divine01-xinyu-306a' THEN 268
    WHEN 'divine01-xinyu-307a' THEN 274
    WHEN 'divine01-xinyu-308a' THEN 180
    WHEN 'divine01-xinyu-309a' THEN 309
    WHEN 'divine01-xinyu-309z' THEN 1229
    WHEN 'divine01-xinyu-310z' THEN 428
    WHEN 'divine01-xinyu-313z' THEN 2544
    WHEN 'divine01-xinyu-314z' THEN 1513
    WHEN 'divine01-xinyu-315z' THEN 1037
    WHEN 'divine01-xinyu-320z' THEN 2406
    WHEN 'divine01-xinyu-321z' THEN 2418
    WHEN 'divine01-xinyu-322a' THEN 843
    WHEN 'divine01-xinyu-324z' THEN 1648
    WHEN 'divine01-xinyu-325z' THEN 1675
    WHEN 'divine01-xinyu-326z' THEN 1646
    WHEN 'divine01-xinyu-327z' THEN 2430
    WHEN 'divine01-xinyu-328z' THEN 2857
    WHEN 'divine01-xinyu-329z' THEN 1473
    WHEN 'divine01-xinyu-331a' THEN 1174
    WHEN 'divine01-xinyu-332a' THEN 1119
    WHEN 'divine01-xinyu-334a' THEN 11179
    WHEN 'divine01-xinyu-336z' THEN 323
    WHEN 'divine01-xinyu-338z' THEN 1645
    WHEN 'divine01-xinyu-339z' THEN 214
    WHEN 'divine01-xinyu-340z' THEN 1141
    WHEN 'divine01-xinyu-341z' THEN 1374
    WHEN 'divine01-xinyu-343z' THEN 3517
    WHEN 'divine01-yeonji-101z' THEN 3996
    WHEN 'divine01-yeonji-102z' THEN 3568
    WHEN 'divine01-yeonji-103z' THEN 3415
    WHEN 'divine01-yeonji-104z' THEN 3497
    WHEN 'divine01-yeonji-105z' THEN 3426
    WHEN 'divine01-yeonji-106z' THEN 3566
    WHEN 'divine01-yeonji-107z' THEN 3580
    WHEN 'divine01-yeonji-108z' THEN 3602
    WHEN 'divine01-yeonji-109z' THEN 2641
    WHEN 'divine01-yeonji-110z' THEN 2460
    WHEN 'divine01-yeonji-111z' THEN 2476
    WHEN 'divine01-yeonji-112z' THEN 2464
    WHEN 'divine01-yeonji-113z' THEN 2460
    WHEN 'divine01-yeonji-114z' THEN 2503
    WHEN 'divine01-yeonji-115z' THEN 2498
    WHEN 'divine01-yeonji-116z' THEN 2421
    WHEN 'divine01-yeonji-117z' THEN 3175
    WHEN 'divine01-yeonji-118z' THEN 3161
    WHEN 'divine01-yeonji-119z' THEN 3181
    WHEN 'divine01-yeonji-120z' THEN 3226
    WHEN 'divine01-yeonji-201z' THEN 464
    WHEN 'divine01-yeonji-202z' THEN 488
    WHEN 'divine01-yeonji-203z' THEN 497
    WHEN 'divine01-yeonji-204z' THEN 411
    WHEN 'divine01-yeonji-205z' THEN 835
    WHEN 'divine01-yeonji-206z' THEN 855
    WHEN 'divine01-yeonji-207z' THEN 50
    WHEN 'divine01-yeonji-301a' THEN 533
    WHEN 'divine01-yeonji-302a' THEN 480
    WHEN 'divine01-yeonji-303a' THEN 622
    WHEN 'divine01-yeonji-304a' THEN 392
    WHEN 'divine01-yeonji-307a' THEN 177
    WHEN 'divine01-yeonji-308a' THEN 199
    WHEN 'divine01-yeonji-309a' THEN 314
    WHEN 'divine01-yeonji-309z' THEN 1213
    WHEN 'divine01-yeonji-310z' THEN 418
    WHEN 'divine01-yeonji-313z' THEN 2512
    WHEN 'divine01-yeonji-314z' THEN 1621
    WHEN 'divine01-yeonji-315z' THEN 1253
    WHEN 'divine01-yeonji-322a' THEN 878
    WHEN 'divine01-yeonji-324z' THEN 903
    WHEN 'divine01-yeonji-325z' THEN 862
    WHEN 'divine01-yeonji-326z' THEN 892
    WHEN 'divine01-yeonji-328z' THEN 3079
    WHEN 'divine01-yeonji-329z' THEN 1362
    WHEN 'divine01-yeonji-331a' THEN 1060
    WHEN 'divine01-yeonji-332a' THEN 1107
    WHEN 'divine01-yeonji-334a' THEN 12148
    WHEN 'divine01-yeonji-336z' THEN 323
    WHEN 'divine01-yeonji-337z' THEN 2106
    WHEN 'divine01-yeonji-338z' THEN 1651
    WHEN 'divine01-yeonji-339z' THEN 214
    WHEN 'divine01-yeonji-340z' THEN 1180
    WHEN 'divine01-yeonji-341z' THEN 1398
    WHEN 'divine01-yeonji-343z' THEN 3522
    WHEN 'divine01-yooyeon-101z' THEN 6052
    WHEN 'divine01-yooyeon-102z' THEN 4277
    WHEN 'divine01-yooyeon-103z' THEN 4291
    WHEN 'divine01-yooyeon-104z' THEN 4366
    WHEN 'divine01-yooyeon-105z' THEN 4255
    WHEN 'divine01-yooyeon-106z' THEN 4290
    WHEN 'divine01-yooyeon-107z' THEN 4244
    WHEN 'divine01-yooyeon-108z' THEN 4414
    WHEN 'divine01-yooyeon-109z' THEN 4556
    WHEN 'divine01-yooyeon-110z' THEN 4090
    WHEN 'divine01-yooyeon-111z' THEN 4155
    WHEN 'divine01-yooyeon-112z' THEN 4157
    WHEN 'divine01-yooyeon-113z' THEN 4137
    WHEN 'divine01-yooyeon-114z' THEN 4205
    WHEN 'divine01-yooyeon-115z' THEN 4179
    WHEN 'divine01-yooyeon-116z' THEN 4119
    WHEN 'divine01-yooyeon-117z' THEN 5154
    WHEN 'divine01-yooyeon-118z' THEN 4960
    WHEN 'divine01-yooyeon-119z' THEN 4884
    WHEN 'divine01-yooyeon-120z' THEN 4861
    WHEN 'divine01-yooyeon-201z' THEN 760
    WHEN 'divine01-yooyeon-202z' THEN 740
    WHEN 'divine01-yooyeon-204z' THEN 1014
    WHEN 'divine01-yooyeon-205z' THEN 1544
    WHEN 'divine01-yooyeon-206z' THEN 1470
    WHEN 'divine01-yooyeon-208z' THEN 191
    WHEN 'divine01-yooyeon-301a' THEN 623
    WHEN 'divine01-yooyeon-302a' THEN 684
    WHEN 'divine01-yooyeon-303a' THEN 625
    WHEN 'divine01-yooyeon-304a' THEN 650
    WHEN 'divine01-yooyeon-309a' THEN 281
    WHEN 'divine01-yooyeon-309z' THEN 1217
    WHEN 'divine01-yooyeon-310z' THEN 403
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('divine01-nakyoung-326z', 1690),
    ('divine01-nakyoung-328z', 2235),
    ('divine01-nakyoung-329z', 1284),
    ('divine01-nakyoung-331a', 1218),
    ('divine01-nakyoung-332a', 1204),
    ('divine01-nakyoung-334a', 8597),
    ('divine01-nakyoung-337z', 2045),
    ('divine01-nakyoung-338z', 1555),
    ('divine01-nakyoung-339z', 213),
    ('divine01-nakyoung-340z', 1101),
    ('divine01-nakyoung-341z', 1393),
    ('divine01-nakyoung-342z', 2483),
    ('divine01-nakyoung-343z', 3094),
    ('divine01-nien-101z', 4402),
    ('divine01-nien-102z', 3207),
    ('divine01-nien-103z', 3204),
    ('divine01-nien-104z', 3211),
    ('divine01-nien-105z', 3241),
    ('divine01-nien-106z', 3109),
    ('divine01-nien-107z', 3187),
    ('divine01-nien-108z', 3142),
    ('divine01-nien-109z', 2558),
    ('divine01-nien-110z', 2164),
    ('divine01-nien-111z', 2039),
    ('divine01-nien-112z', 2077),
    ('divine01-nien-113z', 2159),
    ('divine01-nien-114z', 2131),
    ('divine01-nien-115z', 2126),
    ('divine01-nien-116z', 2067),
    ('divine01-nien-117z', 2955),
    ('divine01-nien-118z', 2753),
    ('divine01-nien-119z', 2764),
    ('divine01-nien-120z', 2769),
    ('divine01-nien-201z', 526),
    ('divine01-nien-202z', 445),
    ('divine01-nien-203z', 499),
    ('divine01-nien-204z', 455),
    ('divine01-nien-205z', 848),
    ('divine01-nien-206z', 813),
    ('divine01-nien-301a', 615),
    ('divine01-nien-302a', 621),
    ('divine01-nien-303a', 540),
    ('divine01-nien-304a', 556),
    ('divine01-nien-305a', 168),
    ('divine01-nien-307a', 234),
    ('divine01-nien-308a', 254),
    ('divine01-nien-309a', 320),
    ('divine01-nien-309z', 1204),
    ('divine01-nien-310z', 389),
    ('divine01-nien-313z', 2254),
    ('divine01-nien-314z', 1480),
    ('divine01-nien-315z', 1230),
    ('divine01-nien-322a', 845),
    ('divine01-nien-324z', 971),
    ('divine01-nien-325z', 1023),
    ('divine01-nien-326z', 1006),
    ('divine01-nien-327z', 2275),
    ('divine01-nien-328z', 2221),
    ('divine01-nien-329z', 1325),
    ('divine01-nien-331a', 859),
    ('divine01-nien-332a', 943),
    ('divine01-nien-334a', 10306),
    ('divine01-nien-338z', 1527),
    ('divine01-nien-340z', 1067),
    ('divine01-nien-341z', 1296),
    ('divine01-nien-343z', 2865),
    ('divine01-seoah-101z', 3880),
    ('divine01-seoah-102z', 3235),
    ('divine01-seoah-103z', 3291),
    ('divine01-seoah-104z', 3223),
    ('divine01-seoah-105z', 3317),
    ('divine01-seoah-106z', 3264),
    ('divine01-seoah-107z', 3255),
    ('divine01-seoah-108z', 3330),
    ('divine01-seoah-109z', 2317),
    ('divine01-seoah-110z', 2159),
    ('divine01-seoah-111z', 2131),
    ('divine01-seoah-112z', 2182),
    ('divine01-seoah-113z', 2148),
    ('divine01-seoah-114z', 2145),
    ('divine01-seoah-115z', 2177),
    ('divine01-seoah-116z', 2099),
    ('divine01-seoah-117z', 2633),
    ('divine01-seoah-118z', 2481),
    ('divine01-seoah-119z', 2508),
    ('divine01-seoah-120z', 2483),
    ('divine01-seoah-202z', 490),
    ('divine01-seoah-203z', 542),
    ('divine01-seoah-204z', 471),
    ('divine01-seoah-205z', 715),
    ('divine01-seoah-206z', 754),
    ('divine01-seoah-301a', 588),
    ('divine01-seoah-302a', 615),
    ('divine01-seoah-303a', 634),
    ('divine01-seoah-304a', 505),
    ('divine01-seoah-306a', 209),
    ('divine01-seoah-307a', 229),
    ('divine01-seoah-308a', 178),
    ('divine01-seoah-309a', 301),
    ('divine01-seoah-309z', 1163),
    ('divine01-seoah-310z', 378),
    ('divine01-seoah-311z', 138),
    ('divine01-seoah-313z', 2334),
    ('divine01-seoah-314z', 857),
    ('divine01-seoah-315z', 969),
    ('divine01-seoah-318z', 2194),
    ('divine01-seoah-319z', 2277),
    ('divine01-seoah-322a', 849),
    ('divine01-seoah-324z', 887),
    ('divine01-seoah-325z', 850),
    ('divine01-seoah-326z', 879),
    ('divine01-seoah-329z', 1274),
    ('divine01-seoah-338z', 1604),
    ('divine01-seoyeon-101z', 4979),
    ('divine01-seoyeon-102z', 4065),
    ('divine01-seoyeon-103z', 4127),
    ('divine01-seoyeon-104z', 3995),
    ('divine01-seoyeon-105z', 4017),
    ('divine01-seoyeon-106z', 4110),
    ('divine01-seoyeon-107z', 4041),
    ('divine01-seoyeon-108z', 4155),
    ('divine01-seoyeon-109z', 3888),
    ('divine01-seoyeon-110z', 3599),
    ('divine01-seoyeon-111z', 3570),
    ('divine01-seoyeon-112z', 3596),
    ('divine01-seoyeon-113z', 3558),
    ('divine01-seoyeon-114z', 3631),
    ('divine01-seoyeon-115z', 3687),
    ('divine01-seoyeon-116z', 3478),
    ('divine01-seoyeon-117z', 5142),
    ('divine01-seoyeon-118z', 4949),
    ('divine01-seoyeon-119z', 5025),
    ('divine01-seoyeon-120z', 5144),
    ('divine01-seoyeon-202z', 831),
    ('divine01-seoyeon-204z', 998),
    ('divine01-seoyeon-205z', 1863),
    ('divine01-seoyeon-206z', 1791),
    ('divine01-seoyeon-301a', 671),
    ('divine01-seoyeon-302a', 654),
    ('divine01-seoyeon-303a', 631),
    ('divine01-seoyeon-304a', 637),
    ('divine01-seoyeon-306a', 269),
    ('divine01-seoyeon-307a', 239),
    ('divine01-seoyeon-308a', 254),
    ('divine01-seoyeon-309a', 260),
    ('divine01-seoyeon-309z', 1238),
    ('divine01-seoyeon-310z', 393),
    ('divine01-seoyeon-313z', 2516),
    ('divine01-seoyeon-314z', 1664),
    ('divine01-seoyeon-315z', 1029),
    ('divine01-seoyeon-322a', 819),
    ('divine01-seoyeon-324z', 1988),
    ('divine01-seoyeon-325z', 2077),
    ('divine01-seoyeon-326z', 2017),
    ('divine01-seoyeon-327z', 2310),
    ('divine01-seoyeon-329z', 1329),
    ('divine01-seoyeon-335z', 2640),
    ('divine01-seoyeon-338z', 1595),
    ('divine01-shion-101z', 3245),
    ('divine01-shion-102z', 3005),
    ('divine01-shion-103z', 2929),
    ('divine01-shion-104z', 3007),
    ('divine01-shion-105z', 2966),
    ('divine01-shion-106z', 2916),
    ('divine01-shion-107z', 3002),
    ('divine01-shion-108z', 3023),
    ('divine01-shion-109z', 2175),
    ('divine01-shion-110z', 1998),
    ('divine01-shion-111z', 2074),
    ('divine01-shion-112z', 2080),
    ('divine01-shion-113z', 1985),
    ('divine01-shion-114z', 2046),
    ('divine01-shion-115z', 2088),
    ('divine01-shion-116z', 2093),
    ('divine01-shion-117z', 2340),
    ('divine01-shion-118z', 2301),
    ('divine01-shion-119z', 2291),
    ('divine01-shion-120z', 2290),
    ('divine01-shion-201z', 433),
    ('divine01-shion-202z', 432),
    ('divine01-shion-205z', 693),
    ('divine01-shion-206z', 629),
    ('divine01-shion-207z', 60),
    ('divine01-shion-301a', 633),
    ('divine01-shion-302a', 596),
    ('divine01-shion-303a', 662),
    ('divine01-shion-304a', 454),
    ('divine01-shion-305a', 184),
    ('divine01-shion-306a', 174),
    ('divine01-shion-307a', 211),
    ('divine01-shion-308a', 200),
    ('divine01-shion-309a', 334),
    ('divine01-shion-309z', 1146),
    ('divine01-shion-310z', 369),
    ('divine01-shion-311z', 139),
    ('divine01-shion-313z', 2286),
    ('divine01-shion-314z', 980),
    ('divine01-shion-315z', 972),
    ('divine01-shion-322a', 847),
    ('divine01-shion-324z', 906),
    ('divine01-shion-325z', 872),
    ('divine01-shion-326z', 910),
    ('divine01-shion-329z', 1263),
    ('divine01-shion-330z', 3596),
    ('divine01-shion-338z', 1550),
    ('divine01-sohyun-101z', 4821),
    ('divine01-sohyun-102z', 3422),
    ('divine01-sohyun-103z', 3503),
    ('divine01-sohyun-104z', 3411),
    ('divine01-sohyun-105z', 3374),
    ('divine01-sohyun-106z', 3412),
    ('divine01-sohyun-107z', 3558),
    ('divine01-sohyun-108z', 3371),
    ('divine01-sohyun-109z', 2935),
    ('divine01-sohyun-110z', 2673),
    ('divine01-sohyun-111z', 2606),
    ('divine01-sohyun-112z', 2635),
    ('divine01-sohyun-113z', 2675),
    ('divine01-sohyun-114z', 2657),
    ('divine01-sohyun-115z', 2629),
    ('divine01-sohyun-116z', 2618),
    ('divine01-sohyun-117z', 3448),
    ('divine01-sohyun-118z', 3249),
    ('divine01-sohyun-119z', 3271),
    ('divine01-sohyun-120z', 3240),
    ('divine01-sohyun-201z', 570),
    ('divine01-sohyun-202z', 544),
    ('divine01-sohyun-203z', 632),
    ('divine01-sohyun-205z', 997),
    ('divine01-sohyun-206z', 1052),
    ('divine01-sohyun-207z', 40),
    ('divine01-sohyun-301a', 637),
    ('divine01-sohyun-302a', 621),
    ('divine01-sohyun-303a', 587),
    ('divine01-sohyun-304a', 551),
    ('divine01-sohyun-305a', 261),
    ('divine01-sohyun-306a', 178),
    ('divine01-sohyun-307a', 258),
    ('divine01-sohyun-308a', 194),
    ('divine01-sohyun-309a', 290),
    ('divine01-sohyun-309z', 1200),
    ('divine01-sohyun-310z', 381),
    ('divine01-sohyun-313z', 2356),
    ('divine01-sohyun-314z', 1496),
    ('divine01-sohyun-315z', 1253),
    ('divine01-sohyun-322a', 910),
    ('divine01-sohyun-324z', 1781),
    ('divine01-sohyun-325z', 1742),
    ('divine01-sohyun-326z', 1652),
    ('divine01-sohyun-327z', 2356),
    ('divine01-sohyun-328z', 2217),
    ('divine01-sohyun-329z', 1282),
    ('divine01-sohyun-331a', 1189),
    ('divine01-sohyun-332a', 1112),
    ('divine01-sohyun-334a', 10016),
    ('divine01-sohyun-336z', 340),
    ('divine01-sohyun-338z', 1599),
    ('divine01-sohyun-339z', 212),
    ('divine01-sohyun-340z', 1134),
    ('divine01-sohyun-341z', 1325),
    ('divine01-sohyun-343z', 3015),
    ('divine01-soomin-101z', 4919),
    ('divine01-soomin-102z', 3231),
    ('divine01-soomin-103z', 3217),
    ('divine01-soomin-104z', 3189),
    ('divine01-soomin-105z', 3185),
    ('divine01-soomin-106z', 3174),
    ('divine01-soomin-107z', 3144),
    ('divine01-soomin-108z', 3123),
    ('divine01-soomin-109z', 2750),
    ('divine01-soomin-110z', 2234),
    ('divine01-soomin-111z', 2242),
    ('divine01-soomin-112z', 2202),
    ('divine01-soomin-113z', 2288),
    ('divine01-soomin-114z', 2334),
    ('divine01-soomin-115z', 2262),
    ('divine01-soomin-116z', 2289),
    ('divine01-soomin-117z', 3127),
    ('divine01-soomin-118z', 2817),
    ('divine01-soomin-119z', 2813),
    ('divine01-soomin-120z', 2794),
    ('divine01-soomin-201z', 494),
    ('divine01-soomin-202z', 510),
    ('divine01-soomin-204z', 495),
    ('divine01-soomin-205z', 897),
    ('divine01-soomin-206z', 831),
    ('divine01-soomin-301a', 616),
    ('divine01-soomin-302a', 600),
    ('divine01-soomin-303a', 538),
    ('divine01-soomin-304a', 634),
    ('divine01-soomin-305a', 244),
    ('divine01-soomin-307a', 190),
    ('divine01-soomin-309a', 317),
    ('divine01-soomin-309z', 1218),
    ('divine01-soomin-310z', 364),
    ('divine01-soomin-313z', 2184),
    ('divine01-soomin-314z', 1566),
    ('divine01-soomin-315z', 992),
    ('divine01-soomin-316z', 1798),
    ('divine01-soomin-322a', 818),
    ('divine01-soomin-324z', 780),
    ('divine01-soomin-325z', 783),
    ('divine01-soomin-326z', 829),
    ('divine01-soomin-329z', 1350),
    ('divine01-soomin-330z', 3728),
    ('divine01-soomin-337z', 1938),
    ('divine01-soomin-338z', 1560),
    ('divine01-sullin-101z', 3754),
    ('divine01-sullin-102z', 3286),
    ('divine01-sullin-103z', 3219),
    ('divine01-sullin-104z', 3144),
    ('divine01-sullin-105z', 3137),
    ('divine01-sullin-106z', 3116),
    ('divine01-sullin-107z', 3169),
    ('divine01-sullin-108z', 3269),
    ('divine01-sullin-109z', 2225),
    ('divine01-sullin-110z', 1880),
    ('divine01-sullin-111z', 1939),
    ('divine01-sullin-112z', 1856),
    ('divine01-sullin-113z', 1905),
    ('divine01-sullin-114z', 1892),
    ('divine01-sullin-115z', 1899),
    ('divine01-sullin-116z', 1842),
    ('divine01-sullin-117z', 2373),
    ('divine01-sullin-118z', 2215),
    ('divine01-sullin-119z', 2191),
    ('divine01-sullin-120z', 2166),
    ('divine01-sullin-201z', 478),
    ('divine01-sullin-202z', 512),
    ('divine01-sullin-203z', 452),
    ('divine01-sullin-204z', 390),
    ('divine01-sullin-205z', 610),
    ('divine01-sullin-206z', 647),
    ('divine01-sullin-301a', 596),
    ('divine01-sullin-302a', 601),
    ('divine01-sullin-303a', 652),
    ('divine01-sullin-304a', 274),
    ('divine01-sullin-305a', 208),
    ('divine01-sullin-306a', 171),
    ('divine01-sullin-307a', 178),
    ('divine01-sullin-308a', 206),
    ('divine01-sullin-309a', 300),
    ('divine01-sullin-309z', 1136),
    ('divine01-sullin-310z', 389),
    ('divine01-sullin-313z', 2131),
    ('divine01-sullin-314z', 846),
    ('divine01-sullin-315z', 985),
    ('divine01-sullin-318z', 2137),
    ('divine01-sullin-319z', 2148),
    ('divine01-sullin-322a', 817),
    ('divine01-sullin-324z', 821),
    ('divine01-sullin-325z', 830),
    ('divine01-sullin-326z', 840),
    ('divine01-sullin-329z', 1276),
    ('divine01-sullin-338z', 1512),
    ('divine01-xinyu-101z', 4738),
    ('divine01-xinyu-102z', 3439),
    ('divine01-xinyu-103z', 3514),
    ('divine01-xinyu-104z', 3446),
    ('divine01-xinyu-105z', 3392),
    ('divine01-xinyu-106z', 3406),
    ('divine01-xinyu-107z', 3369),
    ('divine01-xinyu-108z', 3360),
    ('divine01-xinyu-109z', 2844),
    ('divine01-xinyu-110z', 2518),
    ('divine01-xinyu-111z', 2424),
    ('divine01-xinyu-112z', 2448),
    ('divine01-xinyu-113z', 2468),
    ('divine01-xinyu-114z', 2454),
    ('divine01-xinyu-115z', 2503),
    ('divine01-xinyu-116z', 2497),
    ('divine01-xinyu-117z', 3188),
    ('divine01-xinyu-118z', 2969),
    ('divine01-xinyu-119z', 2986),
    ('divine01-xinyu-120z', 3049),
    ('divine01-xinyu-201z', 516),
    ('divine01-xinyu-202z', 557),
    ('divine01-xinyu-204z', 572),
    ('divine01-xinyu-205z', 935),
    ('divine01-xinyu-206z', 898),
    ('divine01-xinyu-301a', 523),
    ('divine01-xinyu-302a', 578),
    ('divine01-xinyu-303a', 626),
    ('divine01-xinyu-304a', 577),
    ('divine01-xinyu-305a', 207),
    ('divine01-xinyu-306a', 267),
    ('divine01-xinyu-307a', 272),
    ('divine01-xinyu-308a', 179),
    ('divine01-xinyu-309a', 304),
    ('divine01-xinyu-309z', 1212),
    ('divine01-xinyu-310z', 413),
    ('divine01-xinyu-313z', 2400),
    ('divine01-xinyu-314z', 1487),
    ('divine01-xinyu-315z', 1027),
    ('divine01-xinyu-320z', 2346),
    ('divine01-xinyu-321z', 2348),
    ('divine01-xinyu-322a', 790),
    ('divine01-xinyu-324z', 1611),
    ('divine01-xinyu-325z', 1626),
    ('divine01-xinyu-326z', 1617),
    ('divine01-xinyu-327z', 2325),
    ('divine01-xinyu-328z', 2294),
    ('divine01-xinyu-329z', 1423),
    ('divine01-xinyu-331a', 1134),
    ('divine01-xinyu-332a', 1077),
    ('divine01-xinyu-334a', 9219),
    ('divine01-xinyu-336z', 322),
    ('divine01-xinyu-338z', 1589),
    ('divine01-xinyu-339z', 211),
    ('divine01-xinyu-340z', 1107),
    ('divine01-xinyu-341z', 1329),
    ('divine01-xinyu-343z', 2985),
    ('divine01-yeonji-101z', 3598),
    ('divine01-yeonji-102z', 3169),
    ('divine01-yeonji-103z', 2992),
    ('divine01-yeonji-104z', 3072),
    ('divine01-yeonji-105z', 3054),
    ('divine01-yeonji-106z', 3185),
    ('divine01-yeonji-107z', 3187),
    ('divine01-yeonji-108z', 3190),
    ('divine01-yeonji-109z', 2249),
    ('divine01-yeonji-110z', 2079),
    ('divine01-yeonji-111z', 2121),
    ('divine01-yeonji-112z', 2066),
    ('divine01-yeonji-113z', 2067),
    ('divine01-yeonji-114z', 2127),
    ('divine01-yeonji-115z', 2128),
    ('divine01-yeonji-116z', 2019),
    ('divine01-yeonji-117z', 2797),
    ('divine01-yeonji-118z', 2769),
    ('divine01-yeonji-119z', 2825),
    ('divine01-yeonji-120z', 2862),
    ('divine01-yeonji-201z', 460),
    ('divine01-yeonji-202z', 485),
    ('divine01-yeonji-203z', 493),
    ('divine01-yeonji-204z', 410),
    ('divine01-yeonji-205z', 830),
    ('divine01-yeonji-206z', 853),
    ('divine01-yeonji-207z', 48),
    ('divine01-yeonji-301a', 516),
    ('divine01-yeonji-302a', 467),
    ('divine01-yeonji-303a', 595),
    ('divine01-yeonji-304a', 382),
    ('divine01-yeonji-307a', 176),
    ('divine01-yeonji-308a', 197),
    ('divine01-yeonji-309a', 308),
    ('divine01-yeonji-309z', 1176),
    ('divine01-yeonji-310z', 393),
    ('divine01-yeonji-313z', 2341),
    ('divine01-yeonji-314z', 1567),
    ('divine01-yeonji-315z', 1220),
    ('divine01-yeonji-322a', 790),
    ('divine01-yeonji-324z', 878),
    ('divine01-yeonji-325z', 847),
    ('divine01-yeonji-326z', 881),
    ('divine01-yeonji-328z', 2336),
    ('divine01-yeonji-329z', 1264),
    ('divine01-yeonji-331a', 1008),
    ('divine01-yeonji-332a', 1056),
    ('divine01-yeonji-334a', 9637),
    ('divine01-yeonji-336z', 322),
    ('divine01-yeonji-337z', 1920),
    ('divine01-yeonji-338z', 1560),
    ('divine01-yeonji-339z', 211),
    ('divine01-yeonji-340z', 1140),
    ('divine01-yeonji-341z', 1336),
    ('divine01-yeonji-343z', 2765),
    ('divine01-yooyeon-101z', 5762),
    ('divine01-yooyeon-102z', 3994),
    ('divine01-yooyeon-103z', 4015),
    ('divine01-yooyeon-104z', 4077),
    ('divine01-yooyeon-105z', 3986),
    ('divine01-yooyeon-106z', 4007),
    ('divine01-yooyeon-107z', 3916),
    ('divine01-yooyeon-108z', 4066),
    ('divine01-yooyeon-109z', 4234),
    ('divine01-yooyeon-110z', 3797),
    ('divine01-yooyeon-111z', 3830),
    ('divine01-yooyeon-112z', 3858),
    ('divine01-yooyeon-113z', 3807),
    ('divine01-yooyeon-114z', 3887),
    ('divine01-yooyeon-115z', 3855),
    ('divine01-yooyeon-116z', 3806),
    ('divine01-yooyeon-117z', 4829),
    ('divine01-yooyeon-118z', 4609),
    ('divine01-yooyeon-119z', 4570),
    ('divine01-yooyeon-120z', 4521),
    ('divine01-yooyeon-201z', 759),
    ('divine01-yooyeon-202z', 739),
    ('divine01-yooyeon-204z', 1010),
    ('divine01-yooyeon-205z', 1534),
    ('divine01-yooyeon-206z', 1466),
    ('divine01-yooyeon-208z', 189),
    ('divine01-yooyeon-301a', 616),
    ('divine01-yooyeon-302a', 678),
    ('divine01-yooyeon-303a', 619),
    ('divine01-yooyeon-304a', 643),
    ('divine01-yooyeon-309a', 280),
    ('divine01-yooyeon-309z', 1210),
    ('divine01-yooyeon-310z', 395)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'divine01-yooyeon-313z' THEN 2465
    WHEN 'divine01-yooyeon-314z' THEN 1604
    WHEN 'divine01-yooyeon-315z' THEN 1225
    WHEN 'divine01-yooyeon-316z' THEN 5473
    WHEN 'divine01-yooyeon-322a' THEN 904
    WHEN 'divine01-yooyeon-324z' THEN 2695
    WHEN 'divine01-yooyeon-325z' THEN 2599
    WHEN 'divine01-yooyeon-326z' THEN 2596
    WHEN 'divine01-yooyeon-328z' THEN 2860
    WHEN 'divine01-yooyeon-329z' THEN 1362
    WHEN 'divine01-yooyeon-330z' THEN 5526
    WHEN 'divine01-yooyeon-331a' THEN 929
    WHEN 'divine01-yooyeon-332a' THEN 1102
    WHEN 'divine01-yooyeon-334a' THEN 11057
    WHEN 'divine01-yooyeon-337z' THEN 2109
    WHEN 'divine01-yooyeon-338z' THEN 1682
    WHEN 'divine01-yooyeon-340z' THEN 1169
    WHEN 'divine01-yooyeon-341z' THEN 1345
    WHEN 'divine01-yooyeon-342z' THEN 2672
    WHEN 'divine01-yooyeon-343z' THEN 3520
    WHEN 'divine01-yubin-101z' THEN 5342
    WHEN 'divine01-yubin-102z' THEN 3518
    WHEN 'divine01-yubin-103z' THEN 3633
    WHEN 'divine01-yubin-104z' THEN 3537
    WHEN 'divine01-yubin-105z' THEN 3575
    WHEN 'divine01-yubin-106z' THEN 3574
    WHEN 'divine01-yubin-107z' THEN 3515
    WHEN 'divine01-yubin-108z' THEN 3507
    WHEN 'divine01-yubin-109z' THEN 2894
    WHEN 'divine01-yubin-110z' THEN 2622
    WHEN 'divine01-yubin-111z' THEN 2611
    WHEN 'divine01-yubin-112z' THEN 2553
    WHEN 'divine01-yubin-113z' THEN 2462
    WHEN 'divine01-yubin-114z' THEN 2601
    WHEN 'divine01-yubin-115z' THEN 2487
    WHEN 'divine01-yubin-116z' THEN 2600
    WHEN 'divine01-yubin-117z' THEN 3392
    WHEN 'divine01-yubin-118z' THEN 2872
    WHEN 'divine01-yubin-119z' THEN 2987
    WHEN 'divine01-yubin-120z' THEN 2976
    WHEN 'divine01-yubin-201z' THEN 531
    WHEN 'divine01-yubin-202z' THEN 475
    WHEN 'divine01-yubin-203z' THEN 477
    WHEN 'divine01-yubin-204z' THEN 477
    WHEN 'divine01-yubin-205z' THEN 773
    WHEN 'divine01-yubin-206z' THEN 776
    WHEN 'divine01-yubin-301a' THEN 609
    WHEN 'divine01-yubin-302a' THEN 618
    WHEN 'divine01-yubin-303a' THEN 611
    WHEN 'divine01-yubin-304a' THEN 542
    WHEN 'divine01-yubin-308a' THEN 221
    WHEN 'divine01-yubin-309a' THEN 283
    WHEN 'divine01-yubin-309z' THEN 1207
    WHEN 'divine01-yubin-310z' THEN 410
    WHEN 'divine01-yubin-313z' THEN 2387
    WHEN 'divine01-yubin-314z' THEN 1672
    WHEN 'divine01-yubin-315z' THEN 1267
    WHEN 'divine01-yubin-316z' THEN 2090
    WHEN 'divine01-yubin-322a' THEN 862
    WHEN 'divine01-yubin-324z' THEN 921
    WHEN 'divine01-yubin-325z' THEN 936
    WHEN 'divine01-yubin-326z' THEN 914
    WHEN 'divine01-yubin-327z' THEN 2499
    WHEN 'divine01-yubin-328z' THEN 2610
    WHEN 'divine01-yubin-329z' THEN 1462
    WHEN 'divine01-yubin-331a' THEN 1208
    WHEN 'divine01-yubin-332a' THEN 1218
    WHEN 'divine01-yubin-334a' THEN 11061
    WHEN 'divine01-yubin-336z' THEN 322
    WHEN 'divine01-yubin-338z' THEN 1652
    WHEN 'divine01-yubin-339z' THEN 215
    WHEN 'divine01-yubin-340z' THEN 1217
    WHEN 'divine01-yubin-341z' THEN 1439
    WHEN 'divine01-yubin-342z' THEN 2653
    WHEN 'divine01-yubin-343z' THEN 3520
    WHEN 'ever01-chaewon-100z' THEN 2114
    WHEN 'ever01-chaewon-101z' THEN 4819
    WHEN 'ever01-chaewon-102z' THEN 4436
    WHEN 'ever01-chaewon-103z' THEN 4467
    WHEN 'ever01-chaewon-104z' THEN 4502
    WHEN 'ever01-chaewon-105z' THEN 4376
    WHEN 'ever01-chaewon-106z' THEN 4480
    WHEN 'ever01-chaewon-107z' THEN 4477
    WHEN 'ever01-chaewon-108z' THEN 4327
    WHEN 'ever01-chaewon-109z' THEN 3150
    WHEN 'ever01-chaewon-110z' THEN 3064
    WHEN 'ever01-chaewon-111z' THEN 3117
    WHEN 'ever01-chaewon-112z' THEN 3148
    WHEN 'ever01-chaewon-113z' THEN 3143
    WHEN 'ever01-chaewon-114z' THEN 3231
    WHEN 'ever01-chaewon-115z' THEN 3054
    WHEN 'ever01-chaewon-116z' THEN 2991
    WHEN 'ever01-chaewon-117z' THEN 4114
    WHEN 'ever01-chaewon-118z' THEN 4197
    WHEN 'ever01-chaewon-119z' THEN 4178
    WHEN 'ever01-chaewon-120z' THEN 4173
    WHEN 'ever01-chaewon-201z' THEN 853
    WHEN 'ever01-chaewon-202z' THEN 830
    WHEN 'ever01-chaewon-203z' THEN 676
    WHEN 'ever01-chaewon-204z' THEN 681
    WHEN 'ever01-chaewon-205z' THEN 1276
    WHEN 'ever01-chaewon-301a' THEN 714
    WHEN 'ever01-chaewon-302a' THEN 599
    WHEN 'ever01-chaewon-303a' THEN 485
    WHEN 'ever01-chaewon-306a' THEN 264
    WHEN 'ever01-chaewon-307a' THEN 258
    WHEN 'ever01-chaewon-309a' THEN 993
    WHEN 'ever01-chaewon-315z' THEN 1360
    WHEN 'ever01-chaewon-317z' THEN 1637
    WHEN 'ever01-chaewon-318z' THEN 1704
    WHEN 'ever01-chaewon-319z' THEN 1630
    WHEN 'ever01-chaewon-320z' THEN 1226
    WHEN 'ever01-chaewon-327a' THEN 330
    WHEN 'ever01-chaewon-330z' THEN 1543
    WHEN 'ever01-chaewon-331z' THEN 1609
    WHEN 'ever01-chaewon-332z' THEN 931
    WHEN 'ever01-chaewon-333z' THEN 1049
    WHEN 'ever01-chaewon-335z' THEN 1588
    WHEN 'ever01-chaewon-336z' THEN 1601
    WHEN 'ever01-chaewon-339z' THEN 688
    WHEN 'ever01-chaewon-340z' THEN 693
    WHEN 'ever01-chaewon-341z' THEN 826
    WHEN 'ever01-chaewon-356z' THEN 1681
    WHEN 'ever01-chaewon-357z' THEN 1719
    WHEN 'ever01-chaeyeon-101z' THEN 4365
    WHEN 'ever01-chaeyeon-102z' THEN 3844
    WHEN 'ever01-chaeyeon-103z' THEN 4034
    WHEN 'ever01-chaeyeon-104z' THEN 3911
    WHEN 'ever01-chaeyeon-105z' THEN 3978
    WHEN 'ever01-chaeyeon-106z' THEN 3971
    WHEN 'ever01-chaeyeon-107z' THEN 3912
    WHEN 'ever01-chaeyeon-108z' THEN 3896
    WHEN 'ever01-chaeyeon-109z' THEN 2821
    WHEN 'ever01-chaeyeon-110z' THEN 2675
    WHEN 'ever01-chaeyeon-111z' THEN 2765
    WHEN 'ever01-chaeyeon-112z' THEN 2726
    WHEN 'ever01-chaeyeon-113z' THEN 2716
    WHEN 'ever01-chaeyeon-114z' THEN 2769
    WHEN 'ever01-chaeyeon-115z' THEN 2669
    WHEN 'ever01-chaeyeon-116z' THEN 2738
    WHEN 'ever01-chaeyeon-117z' THEN 3208
    WHEN 'ever01-chaeyeon-118z' THEN 3147
    WHEN 'ever01-chaeyeon-119z' THEN 3047
    WHEN 'ever01-chaeyeon-120z' THEN 3034
    WHEN 'ever01-chaeyeon-201z' THEN 584
    WHEN 'ever01-chaeyeon-202z' THEN 613
    WHEN 'ever01-chaeyeon-203z' THEN 541
    WHEN 'ever01-chaeyeon-204z' THEN 551
    WHEN 'ever01-chaeyeon-205z' THEN 865
    WHEN 'ever01-chaeyeon-301a' THEN 673
    WHEN 'ever01-chaeyeon-302a' THEN 622
    WHEN 'ever01-chaeyeon-303a' THEN 498
    WHEN 'ever01-chaeyeon-305a' THEN 277
    WHEN 'ever01-chaeyeon-306a' THEN 236
    WHEN 'ever01-chaeyeon-307a' THEN 253
    WHEN 'ever01-chaeyeon-308a' THEN 247
    WHEN 'ever01-chaeyeon-309a' THEN 879
    WHEN 'ever01-chaeyeon-315z' THEN 1374
    WHEN 'ever01-chaeyeon-317z' THEN 746
    WHEN 'ever01-chaeyeon-318z' THEN 733
    WHEN 'ever01-chaeyeon-319z' THEN 756
    WHEN 'ever01-chaeyeon-320z' THEN 517
    WHEN 'ever01-chaeyeon-323a' THEN 964
    WHEN 'ever01-chaeyeon-324a' THEN 628
    WHEN 'ever01-chaeyeon-326a' THEN 741
    WHEN 'ever01-chaeyeon-327a' THEN 321
    WHEN 'ever01-chaeyeon-332z' THEN 925
    WHEN 'ever01-chaeyeon-333z' THEN 1017
    WHEN 'ever01-chaeyeon-334z' THEN 882
    WHEN 'ever01-chaeyeon-338z' THEN 1463
    WHEN 'ever01-chaeyeon-339z' THEN 753
    WHEN 'ever01-chaeyeon-340z' THEN 669
    WHEN 'ever01-chaeyeon-341z' THEN 781
    WHEN 'ever01-chaeyeon-345a' THEN 267
    WHEN 'ever01-chaeyeon-356z' THEN 1929
    WHEN 'ever01-chaeyeon-357z' THEN 1981
    WHEN 'ever01-dahyun-101z' THEN 4209
    WHEN 'ever01-dahyun-102z' THEN 3825
    WHEN 'ever01-dahyun-103z' THEN 3845
    WHEN 'ever01-dahyun-104z' THEN 3777
    WHEN 'ever01-dahyun-105z' THEN 3736
    WHEN 'ever01-dahyun-106z' THEN 3919
    WHEN 'ever01-dahyun-107z' THEN 3848
    WHEN 'ever01-dahyun-108z' THEN 3914
    WHEN 'ever01-dahyun-109z' THEN 2831
    WHEN 'ever01-dahyun-110z' THEN 2757
    WHEN 'ever01-dahyun-111z' THEN 2822
    WHEN 'ever01-dahyun-112z' THEN 2752
    WHEN 'ever01-dahyun-113z' THEN 2740
    WHEN 'ever01-dahyun-114z' THEN 2774
    WHEN 'ever01-dahyun-115z' THEN 2660
    WHEN 'ever01-dahyun-116z' THEN 2760
    WHEN 'ever01-dahyun-117z' THEN 3446
    WHEN 'ever01-dahyun-118z' THEN 3528
    WHEN 'ever01-dahyun-119z' THEN 3406
    WHEN 'ever01-dahyun-120z' THEN 3335
    WHEN 'ever01-dahyun-201z' THEN 642
    WHEN 'ever01-dahyun-202z' THEN 677
    WHEN 'ever01-dahyun-203z' THEN 547
    WHEN 'ever01-dahyun-204z' THEN 575
    WHEN 'ever01-dahyun-206z' THEN 983
    WHEN 'ever01-dahyun-305a' THEN 210
    WHEN 'ever01-dahyun-308a' THEN 208
    WHEN 'ever01-dahyun-309a' THEN 890
    WHEN 'ever01-dahyun-310z' THEN 2104
    WHEN 'ever01-dahyun-317z' THEN 856
    WHEN 'ever01-dahyun-318z' THEN 847
    WHEN 'ever01-dahyun-319z' THEN 939
    WHEN 'ever01-dahyun-320z' THEN 598
    WHEN 'ever01-dahyun-324a' THEN 669
    WHEN 'ever01-dahyun-325a' THEN 780
    WHEN 'ever01-dahyun-327a' THEN 350
    WHEN 'ever01-dahyun-328a' THEN 989
    WHEN 'ever01-dahyun-329z' THEN 261
    WHEN 'ever01-dahyun-332z' THEN 896
    WHEN 'ever01-dahyun-333z' THEN 1075
    WHEN 'ever01-dahyun-334z' THEN 926
    WHEN 'ever01-dahyun-338z' THEN 1418
    WHEN 'ever01-dahyun-339z' THEN 728
    WHEN 'ever01-dahyun-340z' THEN 734
    WHEN 'ever01-dahyun-341z' THEN 872
    WHEN 'ever01-dahyun-356z' THEN 1705
    WHEN 'ever01-dahyun-357z' THEN 1757
    WHEN 'ever01-hayeon-100z' THEN 2186
    WHEN 'ever01-hayeon-101z' THEN 4115
    WHEN 'ever01-hayeon-102z' THEN 3894
    WHEN 'ever01-hayeon-103z' THEN 3985
    WHEN 'ever01-hayeon-104z' THEN 4029
    WHEN 'ever01-hayeon-105z' THEN 3982
    WHEN 'ever01-hayeon-106z' THEN 3989
    WHEN 'ever01-hayeon-107z' THEN 3959
    WHEN 'ever01-hayeon-108z' THEN 3911
    WHEN 'ever01-hayeon-109z' THEN 3332
    WHEN 'ever01-hayeon-110z' THEN 3320
    WHEN 'ever01-hayeon-111z' THEN 3221
    WHEN 'ever01-hayeon-112z' THEN 3233
    WHEN 'ever01-hayeon-113z' THEN 3253
    WHEN 'ever01-hayeon-114z' THEN 3392
    WHEN 'ever01-hayeon-115z' THEN 3294
    WHEN 'ever01-hayeon-116z' THEN 3380
    WHEN 'ever01-hayeon-117z' THEN 4158
    WHEN 'ever01-hayeon-118z' THEN 4020
    WHEN 'ever01-hayeon-119z' THEN 4010
    WHEN 'ever01-hayeon-120z' THEN 3923
    WHEN 'ever01-hayeon-201z' THEN 733
    WHEN 'ever01-hayeon-202z' THEN 701
    WHEN 'ever01-hayeon-203z' THEN 808
    WHEN 'ever01-hayeon-206z' THEN 1299
    WHEN 'ever01-hayeon-304a' THEN 32
    WHEN 'ever01-hayeon-305a' THEN 219
    WHEN 'ever01-hayeon-306a' THEN 192
    WHEN 'ever01-hayeon-307a' THEN 221
    WHEN 'ever01-hayeon-308a' THEN 179
    WHEN 'ever01-hayeon-309a' THEN 988
    WHEN 'ever01-hayeon-312z' THEN 1677
    WHEN 'ever01-hayeon-317z' THEN 1144
    WHEN 'ever01-hayeon-318z' THEN 1123
    WHEN 'ever01-hayeon-319z' THEN 1108
    WHEN 'ever01-hayeon-320z' THEN 832
    WHEN 'ever01-hayeon-321z' THEN 1268
    WHEN 'ever01-hayeon-327a' THEN 333
    WHEN 'ever01-hayeon-328a' THEN 1007
    WHEN 'ever01-hayeon-329z' THEN 297
    WHEN 'ever01-hayeon-332z' THEN 929
    WHEN 'ever01-hayeon-333z' THEN 1008
    WHEN 'ever01-hayeon-335z' THEN 1650
    WHEN 'ever01-hayeon-336z' THEN 1567
    WHEN 'ever01-hayeon-339z' THEN 735
    WHEN 'ever01-hayeon-340z' THEN 683
    WHEN 'ever01-hayeon-341z' THEN 828
    WHEN 'ever01-hayeon-356z' THEN 1687
    WHEN 'ever01-hayeon-357z' THEN 1713
    WHEN 'ever01-hyerin-101z' THEN 4250
    WHEN 'ever01-hyerin-102z' THEN 3789
    WHEN 'ever01-hyerin-103z' THEN 3763
    WHEN 'ever01-hyerin-104z' THEN 3782
    WHEN 'ever01-hyerin-105z' THEN 3725
    WHEN 'ever01-hyerin-106z' THEN 3727
    WHEN 'ever01-hyerin-107z' THEN 3687
    WHEN 'ever01-hyerin-108z' THEN 3725
    WHEN 'ever01-hyerin-109z' THEN 2676
    WHEN 'ever01-hyerin-110z' THEN 2539
    WHEN 'ever01-hyerin-111z' THEN 2473
    WHEN 'ever01-hyerin-112z' THEN 2516
    WHEN 'ever01-hyerin-113z' THEN 2476
    WHEN 'ever01-hyerin-114z' THEN 2500
    WHEN 'ever01-hyerin-115z' THEN 2544
    WHEN 'ever01-hyerin-116z' THEN 2523
    WHEN 'ever01-hyerin-117z' THEN 3330
    WHEN 'ever01-hyerin-118z' THEN 3209
    WHEN 'ever01-hyerin-119z' THEN 3102
    WHEN 'ever01-hyerin-120z' THEN 3106
    WHEN 'ever01-hyerin-201z' THEN 552
    WHEN 'ever01-hyerin-202z' THEN 580
    WHEN 'ever01-hyerin-203z' THEN 467
    WHEN 'ever01-hyerin-204z' THEN 469
    WHEN 'ever01-hyerin-206z' THEN 914
    WHEN 'ever01-hyerin-304a' THEN 29
    WHEN 'ever01-hyerin-305a' THEN 190
    WHEN 'ever01-hyerin-306a' THEN 170
    WHEN 'ever01-hyerin-307a' THEN 193
    WHEN 'ever01-hyerin-308a' THEN 174
    WHEN 'ever01-hyerin-309a' THEN 877
    WHEN 'ever01-hyerin-311z' THEN 289
    WHEN 'ever01-hyerin-317z' THEN 782
    WHEN 'ever01-hyerin-318z' THEN 805
    WHEN 'ever01-hyerin-319z' THEN 812
    WHEN 'ever01-hyerin-320z' THEN 568
    WHEN 'ever01-hyerin-322a' THEN 1375
    WHEN 'ever01-hyerin-324a' THEN 631
    WHEN 'ever01-hyerin-325a' THEN 781
    WHEN 'ever01-hyerin-327a' THEN 338
    WHEN 'ever01-hyerin-330z' THEN 1473
    WHEN 'ever01-hyerin-331z' THEN 1538
    WHEN 'ever01-hyerin-332z' THEN 962
    WHEN 'ever01-hyerin-333z' THEN 1028
    WHEN 'ever01-hyerin-338z' THEN 1469
    WHEN 'ever01-hyerin-339z' THEN 756
    WHEN 'ever01-hyerin-340z' THEN 734
    WHEN 'ever01-hyerin-341z' THEN 844
    WHEN 'ever01-hyerin-345a' THEN 253
    WHEN 'ever01-hyerin-346a' THEN 299
    WHEN 'ever01-hyerin-356z' THEN 2391
    WHEN 'ever01-hyerin-357z' THEN 2491
    WHEN 'ever01-jiwoo-100z' THEN 2354
    WHEN 'ever01-jiwoo-101z' THEN 4570
    WHEN 'ever01-jiwoo-102z' THEN 4254
    WHEN 'ever01-jiwoo-103z' THEN 4254
    WHEN 'ever01-jiwoo-104z' THEN 4325
    WHEN 'ever01-jiwoo-105z' THEN 4113
    WHEN 'ever01-jiwoo-106z' THEN 4109
    WHEN 'ever01-jiwoo-107z' THEN 4306
    WHEN 'ever01-jiwoo-108z' THEN 4101
    WHEN 'ever01-jiwoo-109z' THEN 3037
    WHEN 'ever01-jiwoo-110z' THEN 2929
    WHEN 'ever01-jiwoo-111z' THEN 2924
    WHEN 'ever01-jiwoo-112z' THEN 2897
    WHEN 'ever01-jiwoo-113z' THEN 2822
    WHEN 'ever01-jiwoo-114z' THEN 2879
    WHEN 'ever01-jiwoo-115z' THEN 2980
    WHEN 'ever01-jiwoo-116z' THEN 2872
    WHEN 'ever01-jiwoo-117z' THEN 3547
    WHEN 'ever01-jiwoo-118z' THEN 3404
    WHEN 'ever01-jiwoo-119z' THEN 3316
    WHEN 'ever01-jiwoo-120z' THEN 3468
    WHEN 'ever01-jiwoo-201z' THEN 665
    WHEN 'ever01-jiwoo-202z' THEN 706
    WHEN 'ever01-jiwoo-203z' THEN 611
    WHEN 'ever01-jiwoo-301a' THEN 712
    WHEN 'ever01-jiwoo-302a' THEN 637
    WHEN 'ever01-jiwoo-303a' THEN 481
    WHEN 'ever01-jiwoo-305a' THEN 275
    WHEN 'ever01-jiwoo-306a' THEN 270
    WHEN 'ever01-jiwoo-307a' THEN 274
    WHEN 'ever01-jiwoo-308a' THEN 277
    WHEN 'ever01-jiwoo-309a' THEN 973
    WHEN 'ever01-jiwoo-315z' THEN 1333
    WHEN 'ever01-jiwoo-317z' THEN 1002
    WHEN 'ever01-jiwoo-318z' THEN 1012
    WHEN 'ever01-jiwoo-319z' THEN 1000
    WHEN 'ever01-jiwoo-320z' THEN 711
    WHEN 'ever01-jiwoo-323a' THEN 1013
    WHEN 'ever01-jiwoo-324a' THEN 642
    WHEN 'ever01-jiwoo-326a' THEN 741
    WHEN 'ever01-jiwoo-327a' THEN 336
    WHEN 'ever01-jiwoo-332z' THEN 1002
    WHEN 'ever01-jiwoo-333z' THEN 1095
    WHEN 'ever01-jiwoo-334z' THEN 899
    WHEN 'ever01-jiwoo-338z' THEN 1462
    WHEN 'ever01-jiwoo-339z' THEN 753
    WHEN 'ever01-jiwoo-340z' THEN 690
    WHEN 'ever01-jiwoo-341z' THEN 856
    WHEN 'ever01-jiwoo-346a' THEN 263
    WHEN 'ever01-jiwoo-356z' THEN 2404
    WHEN 'ever01-jiwoo-357z' THEN 2476
    WHEN 'ever01-jiwoo-402z' THEN 64
    WHEN 'ever01-jiyeon-101z' THEN 4215
    WHEN 'ever01-jiyeon-102z' THEN 3904
    WHEN 'ever01-jiyeon-103z' THEN 3985
    WHEN 'ever01-jiyeon-104z' THEN 3964
    WHEN 'ever01-jiyeon-105z' THEN 3939
    WHEN 'ever01-jiyeon-106z' THEN 3986
    WHEN 'ever01-jiyeon-107z' THEN 4039
    WHEN 'ever01-jiyeon-108z' THEN 3925
    WHEN 'ever01-jiyeon-109z' THEN 3221
    WHEN 'ever01-jiyeon-110z' THEN 3213
    WHEN 'ever01-jiyeon-111z' THEN 3225
    WHEN 'ever01-jiyeon-112z' THEN 3187
    WHEN 'ever01-jiyeon-113z' THEN 3274
    WHEN 'ever01-jiyeon-114z' THEN 3130
    WHEN 'ever01-jiyeon-115z' THEN 3278
    WHEN 'ever01-jiyeon-116z' THEN 3168
    WHEN 'ever01-jiyeon-117z' THEN 4181
    WHEN 'ever01-jiyeon-118z' THEN 4149
    WHEN 'ever01-jiyeon-119z' THEN 4158
    WHEN 'ever01-jiyeon-120z' THEN 4242
    WHEN 'ever01-jiyeon-201z' THEN 698
    WHEN 'ever01-jiyeon-202z' THEN 739
    WHEN 'ever01-jiyeon-203z' THEN 750
    WHEN 'ever01-jiyeon-205z' THEN 1319
    WHEN 'ever01-jiyeon-305a' THEN 217
    WHEN 'ever01-jiyeon-307a' THEN 207
    WHEN 'ever01-jiyeon-308a' THEN 229
    WHEN 'ever01-jiyeon-309a' THEN 987
    WHEN 'ever01-jiyeon-311z' THEN 346
    WHEN 'ever01-jiyeon-317z' THEN 1445
    WHEN 'ever01-jiyeon-318z' THEN 1447
    WHEN 'ever01-jiyeon-319z' THEN 1505
    WHEN 'ever01-jiyeon-320z' THEN 1065
    WHEN 'ever01-jiyeon-327a' THEN 337
    WHEN 'ever01-jiyeon-332z' THEN 941
    WHEN 'ever01-jiyeon-333z' THEN 1086
    WHEN 'ever01-jiyeon-335z' THEN 1361
    WHEN 'ever01-jiyeon-336z' THEN 1366
    WHEN 'ever01-jiyeon-339z' THEN 710
    WHEN 'ever01-jiyeon-340z' THEN 724
    WHEN 'ever01-jiyeon-341z' THEN 833
    WHEN 'ever01-jiyeon-356z' THEN 1679
    WHEN 'ever01-jiyeon-357z' THEN 1707
    WHEN 'ever01-joobin-101z' THEN 3770
    WHEN 'ever01-joobin-102z' THEN 3666
    WHEN 'ever01-joobin-103z' THEN 3606
    WHEN 'ever01-joobin-104z' THEN 3701
    WHEN 'ever01-joobin-105z' THEN 3620
    WHEN 'ever01-joobin-106z' THEN 3703
    WHEN 'ever01-joobin-107z' THEN 3717
    WHEN 'ever01-joobin-108z' THEN 3792
    WHEN 'ever01-joobin-109z' THEN 2762
    WHEN 'ever01-joobin-110z' THEN 2662
    WHEN 'ever01-joobin-111z' THEN 2791
    WHEN 'ever01-joobin-112z' THEN 2753
    WHEN 'ever01-joobin-113z' THEN 2686
    WHEN 'ever01-joobin-114z' THEN 2734
    WHEN 'ever01-joobin-115z' THEN 2678
    WHEN 'ever01-joobin-116z' THEN 2724
    WHEN 'ever01-joobin-117z' THEN 3117
    WHEN 'ever01-joobin-118z' THEN 3175
    WHEN 'ever01-joobin-119z' THEN 3040
    WHEN 'ever01-joobin-120z' THEN 3085
    WHEN 'ever01-joobin-201z' THEN 598
    WHEN 'ever01-joobin-202z' THEN 567
    WHEN 'ever01-joobin-203z' THEN 540
    WHEN 'ever01-joobin-204z' THEN 610
    WHEN 'ever01-joobin-206z' THEN 876
    WHEN 'ever01-joobin-304a' THEN 36
    WHEN 'ever01-joobin-305a' THEN 178
    WHEN 'ever01-joobin-306a' THEN 197
    WHEN 'ever01-joobin-307a' THEN 204
    WHEN 'ever01-joobin-308a' THEN 188
    WHEN 'ever01-joobin-309a' THEN 887
    WHEN 'ever01-joobin-312z' THEN 1676
    WHEN 'ever01-joobin-317z' THEN 659
    WHEN 'ever01-joobin-318z' THEN 699
    WHEN 'ever01-joobin-319z' THEN 684
    WHEN 'ever01-joobin-320z' THEN 486
    WHEN 'ever01-joobin-321z' THEN 1221
    WHEN 'ever01-joobin-327a' THEN 309
    WHEN 'ever01-joobin-328a' THEN 975
    WHEN 'ever01-joobin-329z' THEN 257
    WHEN 'ever01-joobin-332z' THEN 963
    WHEN 'ever01-joobin-333z' THEN 1066
    WHEN 'ever01-joobin-335z' THEN 711
    WHEN 'ever01-joobin-336z' THEN 753
    WHEN 'ever01-joobin-339z' THEN 681
    WHEN 'ever01-joobin-340z' THEN 731
    WHEN 'ever01-joobin-341z' THEN 831
    WHEN 'ever01-joobin-356z' THEN 1708
    WHEN 'ever01-joobin-357z' THEN 1763
    WHEN 'ever01-kaede-100z' THEN 2110
    WHEN 'ever01-kaede-101z' THEN 4096
    WHEN 'ever01-kaede-102z' THEN 3696
    WHEN 'ever01-kaede-103z' THEN 3852
    WHEN 'ever01-kaede-104z' THEN 3811
    WHEN 'ever01-kaede-105z' THEN 3929
    WHEN 'ever01-kaede-106z' THEN 3886
    WHEN 'ever01-kaede-107z' THEN 3799
    WHEN 'ever01-kaede-108z' THEN 3911
    WHEN 'ever01-kaede-109z' THEN 2807
    WHEN 'ever01-kaede-110z' THEN 2858
    WHEN 'ever01-kaede-111z' THEN 2683
    WHEN 'ever01-kaede-112z' THEN 2575
    WHEN 'ever01-kaede-113z' THEN 2737
    WHEN 'ever01-kaede-114z' THEN 2816
    WHEN 'ever01-kaede-115z' THEN 2714
    WHEN 'ever01-kaede-116z' THEN 2695
    WHEN 'ever01-kaede-117z' THEN 3682
    WHEN 'ever01-kaede-118z' THEN 3672
    WHEN 'ever01-kaede-119z' THEN 3613
    WHEN 'ever01-kaede-120z' THEN 3625
    WHEN 'ever01-kaede-201z' THEN 577
    WHEN 'ever01-kaede-202z' THEN 648
    WHEN 'ever01-kaede-203z' THEN 519
    WHEN 'ever01-kaede-204z' THEN 538
    WHEN 'ever01-kaede-206z' THEN 1156
    WHEN 'ever01-kaede-305a' THEN 203
    WHEN 'ever01-kaede-306a' THEN 203
    WHEN 'ever01-kaede-307a' THEN 219
    WHEN 'ever01-kaede-308a' THEN 234
    WHEN 'ever01-kaede-309a' THEN 906
    WHEN 'ever01-kaede-311z' THEN 354
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('divine01-yooyeon-313z', 2408),
    ('divine01-yooyeon-314z', 1594),
    ('divine01-yooyeon-315z', 1219),
    ('divine01-yooyeon-316z', 5322),
    ('divine01-yooyeon-322a', 893),
    ('divine01-yooyeon-324z', 2640),
    ('divine01-yooyeon-325z', 2554),
    ('divine01-yooyeon-326z', 2554),
    ('divine01-yooyeon-328z', 2420),
    ('divine01-yooyeon-329z', 1340),
    ('divine01-yooyeon-330z', 4130),
    ('divine01-yooyeon-331a', 907),
    ('divine01-yooyeon-332a', 1071),
    ('divine01-yooyeon-334a', 9227),
    ('divine01-yooyeon-337z', 2069),
    ('divine01-yooyeon-338z', 1650),
    ('divine01-yooyeon-340z', 1153),
    ('divine01-yooyeon-341z', 1320),
    ('divine01-yooyeon-342z', 2596),
    ('divine01-yooyeon-343z', 3166),
    ('divine01-yubin-101z', 4943),
    ('divine01-yubin-102z', 3124),
    ('divine01-yubin-103z', 3228),
    ('divine01-yubin-104z', 3178),
    ('divine01-yubin-105z', 3179),
    ('divine01-yubin-106z', 3183),
    ('divine01-yubin-107z', 3173),
    ('divine01-yubin-108z', 3148),
    ('divine01-yubin-109z', 2551),
    ('divine01-yubin-110z', 2231),
    ('divine01-yubin-111z', 2211),
    ('divine01-yubin-112z', 2189),
    ('divine01-yubin-113z', 2110),
    ('divine01-yubin-114z', 2195),
    ('divine01-yubin-115z', 2150),
    ('divine01-yubin-116z', 2199),
    ('divine01-yubin-117z', 2979),
    ('divine01-yubin-118z', 2524),
    ('divine01-yubin-119z', 2637),
    ('divine01-yubin-120z', 2601),
    ('divine01-yubin-201z', 529),
    ('divine01-yubin-202z', 473),
    ('divine01-yubin-203z', 476),
    ('divine01-yubin-204z', 476),
    ('divine01-yubin-205z', 768),
    ('divine01-yubin-206z', 774),
    ('divine01-yubin-301a', 581),
    ('divine01-yubin-302a', 599),
    ('divine01-yubin-303a', 595),
    ('divine01-yubin-304a', 528),
    ('divine01-yubin-308a', 219),
    ('divine01-yubin-309a', 280),
    ('divine01-yubin-309z', 1179),
    ('divine01-yubin-310z', 393),
    ('divine01-yubin-313z', 2246),
    ('divine01-yubin-314z', 1621),
    ('divine01-yubin-315z', 1229),
    ('divine01-yubin-316z', 1992),
    ('divine01-yubin-322a', 845),
    ('divine01-yubin-324z', 903),
    ('divine01-yubin-325z', 916),
    ('divine01-yubin-326z', 893),
    ('divine01-yubin-327z', 2391),
    ('divine01-yubin-328z', 2080),
    ('divine01-yubin-329z', 1389),
    ('divine01-yubin-331a', 1146),
    ('divine01-yubin-332a', 1167),
    ('divine01-yubin-334a', 9081),
    ('divine01-yubin-336z', 321),
    ('divine01-yubin-338z', 1578),
    ('divine01-yubin-339z', 214),
    ('divine01-yubin-340z', 1153),
    ('divine01-yubin-341z', 1347),
    ('divine01-yubin-342z', 2412),
    ('divine01-yubin-343z', 2819),
    ('ever01-chaewon-100z', 2113),
    ('ever01-chaewon-101z', 4125),
    ('ever01-chaewon-102z', 3805),
    ('ever01-chaewon-103z', 3811),
    ('ever01-chaewon-104z', 3843),
    ('ever01-chaewon-105z', 3740),
    ('ever01-chaewon-106z', 3872),
    ('ever01-chaewon-107z', 3841),
    ('ever01-chaewon-108z', 3756),
    ('ever01-chaewon-109z', 2496),
    ('ever01-chaewon-110z', 2455),
    ('ever01-chaewon-111z', 2430),
    ('ever01-chaewon-112z', 2443),
    ('ever01-chaewon-113z', 2446),
    ('ever01-chaewon-114z', 2536),
    ('ever01-chaewon-115z', 2421),
    ('ever01-chaewon-116z', 2358),
    ('ever01-chaewon-117z', 3929),
    ('ever01-chaewon-118z', 4010),
    ('ever01-chaewon-119z', 3985),
    ('ever01-chaewon-120z', 3963),
    ('ever01-chaewon-201z', 850),
    ('ever01-chaewon-202z', 825),
    ('ever01-chaewon-203z', 674),
    ('ever01-chaewon-204z', 679),
    ('ever01-chaewon-205z', 1273),
    ('ever01-chaewon-301a', 689),
    ('ever01-chaewon-302a', 562),
    ('ever01-chaewon-303a', 462),
    ('ever01-chaewon-306a', 262),
    ('ever01-chaewon-307a', 254),
    ('ever01-chaewon-309a', 980),
    ('ever01-chaewon-315z', 1214),
    ('ever01-chaewon-317z', 1513),
    ('ever01-chaewon-318z', 1584),
    ('ever01-chaewon-319z', 1520),
    ('ever01-chaewon-320z', 1174),
    ('ever01-chaewon-327a', 319),
    ('ever01-chaewon-330z', 1420),
    ('ever01-chaewon-331z', 1481),
    ('ever01-chaewon-332z', 899),
    ('ever01-chaewon-333z', 982),
    ('ever01-chaewon-335z', 1508),
    ('ever01-chaewon-336z', 1521),
    ('ever01-chaewon-339z', 637),
    ('ever01-chaewon-340z', 646),
    ('ever01-chaewon-341z', 782),
    ('ever01-chaewon-356z', 1641),
    ('ever01-chaewon-357z', 1530),
    ('ever01-chaeyeon-101z', 3678),
    ('ever01-chaeyeon-102z', 3164),
    ('ever01-chaeyeon-103z', 3312),
    ('ever01-chaeyeon-104z', 3179),
    ('ever01-chaeyeon-105z', 3286),
    ('ever01-chaeyeon-106z', 3318),
    ('ever01-chaeyeon-107z', 3232),
    ('ever01-chaeyeon-108z', 3227),
    ('ever01-chaeyeon-109z', 2188),
    ('ever01-chaeyeon-110z', 2035),
    ('ever01-chaeyeon-111z', 2103),
    ('ever01-chaeyeon-112z', 2026),
    ('ever01-chaeyeon-113z', 2082),
    ('ever01-chaeyeon-114z', 2126),
    ('ever01-chaeyeon-115z', 2030),
    ('ever01-chaeyeon-116z', 2093),
    ('ever01-chaeyeon-117z', 2999),
    ('ever01-chaeyeon-118z', 2921),
    ('ever01-chaeyeon-119z', 2840),
    ('ever01-chaeyeon-120z', 2844),
    ('ever01-chaeyeon-201z', 579),
    ('ever01-chaeyeon-202z', 606),
    ('ever01-chaeyeon-203z', 537),
    ('ever01-chaeyeon-204z', 549),
    ('ever01-chaeyeon-205z', 864),
    ('ever01-chaeyeon-301a', 641),
    ('ever01-chaeyeon-302a', 571),
    ('ever01-chaeyeon-303a', 476),
    ('ever01-chaeyeon-305a', 273),
    ('ever01-chaeyeon-306a', 226),
    ('ever01-chaeyeon-307a', 248),
    ('ever01-chaeyeon-308a', 236),
    ('ever01-chaeyeon-309a', 859),
    ('ever01-chaeyeon-315z', 1166),
    ('ever01-chaeyeon-317z', 709),
    ('ever01-chaeyeon-318z', 694),
    ('ever01-chaeyeon-319z', 716),
    ('ever01-chaeyeon-320z', 503),
    ('ever01-chaeyeon-323a', 911),
    ('ever01-chaeyeon-324a', 606),
    ('ever01-chaeyeon-326a', 684),
    ('ever01-chaeyeon-327a', 298),
    ('ever01-chaeyeon-332z', 844),
    ('ever01-chaeyeon-333z', 912),
    ('ever01-chaeyeon-334z', 787),
    ('ever01-chaeyeon-338z', 1220),
    ('ever01-chaeyeon-339z', 642),
    ('ever01-chaeyeon-340z', 597),
    ('ever01-chaeyeon-341z', 686),
    ('ever01-chaeyeon-345a', 266),
    ('ever01-chaeyeon-356z', 1817),
    ('ever01-chaeyeon-357z', 1695),
    ('ever01-dahyun-101z', 3474),
    ('ever01-dahyun-102z', 3171),
    ('ever01-dahyun-103z', 3178),
    ('ever01-dahyun-104z', 3104),
    ('ever01-dahyun-105z', 3072),
    ('ever01-dahyun-106z', 3256),
    ('ever01-dahyun-107z', 3217),
    ('ever01-dahyun-108z', 3250),
    ('ever01-dahyun-109z', 2162),
    ('ever01-dahyun-110z', 2062),
    ('ever01-dahyun-111z', 2141),
    ('ever01-dahyun-112z', 2120),
    ('ever01-dahyun-113z', 2009),
    ('ever01-dahyun-114z', 2043),
    ('ever01-dahyun-115z', 2037),
    ('ever01-dahyun-116z', 2080),
    ('ever01-dahyun-117z', 3244),
    ('ever01-dahyun-118z', 3247),
    ('ever01-dahyun-119z', 3206),
    ('ever01-dahyun-120z', 3154),
    ('ever01-dahyun-201z', 637),
    ('ever01-dahyun-202z', 674),
    ('ever01-dahyun-203z', 545),
    ('ever01-dahyun-204z', 573),
    ('ever01-dahyun-206z', 982),
    ('ever01-dahyun-305a', 209),
    ('ever01-dahyun-308a', 195),
    ('ever01-dahyun-309a', 848),
    ('ever01-dahyun-310z', 1935),
    ('ever01-dahyun-317z', 807),
    ('ever01-dahyun-318z', 799),
    ('ever01-dahyun-319z', 880),
    ('ever01-dahyun-320z', 588),
    ('ever01-dahyun-324a', 625),
    ('ever01-dahyun-325a', 738),
    ('ever01-dahyun-327a', 329),
    ('ever01-dahyun-328a', 967),
    ('ever01-dahyun-329z', 257),
    ('ever01-dahyun-332z', 824),
    ('ever01-dahyun-333z', 982),
    ('ever01-dahyun-334z', 799),
    ('ever01-dahyun-338z', 1146),
    ('ever01-dahyun-339z', 629),
    ('ever01-dahyun-340z', 642),
    ('ever01-dahyun-341z', 733),
    ('ever01-dahyun-356z', 1587),
    ('ever01-dahyun-357z', 1477),
    ('ever01-hayeon-100z', 2182),
    ('ever01-hayeon-101z', 3464),
    ('ever01-hayeon-102z', 3298),
    ('ever01-hayeon-103z', 3308),
    ('ever01-hayeon-104z', 3366),
    ('ever01-hayeon-105z', 3365),
    ('ever01-hayeon-106z', 3351),
    ('ever01-hayeon-107z', 3326),
    ('ever01-hayeon-108z', 3306),
    ('ever01-hayeon-109z', 2707),
    ('ever01-hayeon-110z', 2722),
    ('ever01-hayeon-111z', 2642),
    ('ever01-hayeon-112z', 2621),
    ('ever01-hayeon-113z', 2656),
    ('ever01-hayeon-114z', 2742),
    ('ever01-hayeon-115z', 2664),
    ('ever01-hayeon-116z', 2698),
    ('ever01-hayeon-117z', 3934),
    ('ever01-hayeon-118z', 3789),
    ('ever01-hayeon-119z', 3802),
    ('ever01-hayeon-120z', 3766),
    ('ever01-hayeon-201z', 729),
    ('ever01-hayeon-202z', 699),
    ('ever01-hayeon-203z', 806),
    ('ever01-hayeon-206z', 1296),
    ('ever01-hayeon-304a', 31),
    ('ever01-hayeon-305a', 216),
    ('ever01-hayeon-306a', 187),
    ('ever01-hayeon-307a', 219),
    ('ever01-hayeon-308a', 177),
    ('ever01-hayeon-309a', 963),
    ('ever01-hayeon-312z', 1536),
    ('ever01-hayeon-317z', 1081),
    ('ever01-hayeon-318z', 1058),
    ('ever01-hayeon-319z', 1060),
    ('ever01-hayeon-320z', 822),
    ('ever01-hayeon-321z', 1167),
    ('ever01-hayeon-327a', 317),
    ('ever01-hayeon-328a', 987),
    ('ever01-hayeon-329z', 294),
    ('ever01-hayeon-332z', 886),
    ('ever01-hayeon-333z', 956),
    ('ever01-hayeon-335z', 1548),
    ('ever01-hayeon-336z', 1447),
    ('ever01-hayeon-339z', 676),
    ('ever01-hayeon-340z', 647),
    ('ever01-hayeon-341z', 756),
    ('ever01-hayeon-356z', 1646),
    ('ever01-hayeon-357z', 1513),
    ('ever01-hyerin-101z', 3519),
    ('ever01-hyerin-102z', 3019),
    ('ever01-hyerin-103z', 3047),
    ('ever01-hyerin-104z', 3066),
    ('ever01-hyerin-105z', 2982),
    ('ever01-hyerin-106z', 2995),
    ('ever01-hyerin-107z', 2984),
    ('ever01-hyerin-108z', 3007),
    ('ever01-hyerin-109z', 2026),
    ('ever01-hyerin-110z', 1863),
    ('ever01-hyerin-111z', 1849),
    ('ever01-hyerin-112z', 1866),
    ('ever01-hyerin-113z', 1831),
    ('ever01-hyerin-114z', 1859),
    ('ever01-hyerin-115z', 1897),
    ('ever01-hyerin-116z', 1875),
    ('ever01-hyerin-117z', 3127),
    ('ever01-hyerin-118z', 2982),
    ('ever01-hyerin-119z', 2899),
    ('ever01-hyerin-120z', 2926),
    ('ever01-hyerin-201z', 547),
    ('ever01-hyerin-202z', 576),
    ('ever01-hyerin-203z', 465),
    ('ever01-hyerin-204z', 464),
    ('ever01-hyerin-206z', 913),
    ('ever01-hyerin-304a', 28),
    ('ever01-hyerin-305a', 185),
    ('ever01-hyerin-306a', 169),
    ('ever01-hyerin-307a', 191),
    ('ever01-hyerin-308a', 173),
    ('ever01-hyerin-309a', 818),
    ('ever01-hyerin-311z', 280),
    ('ever01-hyerin-317z', 719),
    ('ever01-hyerin-318z', 749),
    ('ever01-hyerin-319z', 754),
    ('ever01-hyerin-320z', 553),
    ('ever01-hyerin-322a', 1283),
    ('ever01-hyerin-324a', 607),
    ('ever01-hyerin-325a', 721),
    ('ever01-hyerin-327a', 318),
    ('ever01-hyerin-330z', 1227),
    ('ever01-hyerin-331z', 1287),
    ('ever01-hyerin-332z', 831),
    ('ever01-hyerin-333z', 895),
    ('ever01-hyerin-338z', 1167),
    ('ever01-hyerin-339z', 617),
    ('ever01-hyerin-340z', 614),
    ('ever01-hyerin-341z', 709),
    ('ever01-hyerin-345a', 252),
    ('ever01-hyerin-346a', 298),
    ('ever01-hyerin-356z', 2246),
    ('ever01-hyerin-357z', 2082),
    ('ever01-jiwoo-100z', 2353),
    ('ever01-jiwoo-101z', 3918),
    ('ever01-jiwoo-102z', 3593),
    ('ever01-jiwoo-103z', 3609),
    ('ever01-jiwoo-104z', 3577),
    ('ever01-jiwoo-105z', 3475),
    ('ever01-jiwoo-106z', 3486),
    ('ever01-jiwoo-107z', 3629),
    ('ever01-jiwoo-108z', 3407),
    ('ever01-jiwoo-109z', 2391),
    ('ever01-jiwoo-110z', 2282),
    ('ever01-jiwoo-111z', 2259),
    ('ever01-jiwoo-112z', 2220),
    ('ever01-jiwoo-113z', 2200),
    ('ever01-jiwoo-114z', 2250),
    ('ever01-jiwoo-115z', 2324),
    ('ever01-jiwoo-116z', 2230),
    ('ever01-jiwoo-117z', 3315),
    ('ever01-jiwoo-118z', 3190),
    ('ever01-jiwoo-119z', 3119),
    ('ever01-jiwoo-120z', 3241),
    ('ever01-jiwoo-201z', 660),
    ('ever01-jiwoo-202z', 700),
    ('ever01-jiwoo-203z', 610),
    ('ever01-jiwoo-301a', 693),
    ('ever01-jiwoo-302a', 598),
    ('ever01-jiwoo-303a', 460),
    ('ever01-jiwoo-305a', 274),
    ('ever01-jiwoo-306a', 266),
    ('ever01-jiwoo-307a', 270),
    ('ever01-jiwoo-308a', 269),
    ('ever01-jiwoo-309a', 940),
    ('ever01-jiwoo-315z', 1161),
    ('ever01-jiwoo-317z', 957),
    ('ever01-jiwoo-318z', 965),
    ('ever01-jiwoo-319z', 949),
    ('ever01-jiwoo-320z', 699),
    ('ever01-jiwoo-323a', 958),
    ('ever01-jiwoo-324a', 617),
    ('ever01-jiwoo-326a', 702),
    ('ever01-jiwoo-327a', 324),
    ('ever01-jiwoo-332z', 912),
    ('ever01-jiwoo-333z', 999),
    ('ever01-jiwoo-334z', 822),
    ('ever01-jiwoo-338z', 1289),
    ('ever01-jiwoo-339z', 679),
    ('ever01-jiwoo-340z', 630),
    ('ever01-jiwoo-341z', 765),
    ('ever01-jiwoo-346a', 262),
    ('ever01-jiwoo-356z', 2230),
    ('ever01-jiwoo-357z', 1976),
    ('ever01-jiwoo-402z', 63),
    ('ever01-jiyeon-101z', 3606),
    ('ever01-jiyeon-102z', 3261),
    ('ever01-jiyeon-103z', 3393),
    ('ever01-jiyeon-104z', 3340),
    ('ever01-jiyeon-105z', 3337),
    ('ever01-jiyeon-106z', 3349),
    ('ever01-jiyeon-107z', 3404),
    ('ever01-jiyeon-108z', 3370),
    ('ever01-jiyeon-109z', 2560),
    ('ever01-jiyeon-110z', 2541),
    ('ever01-jiyeon-111z', 2524),
    ('ever01-jiyeon-112z', 2587),
    ('ever01-jiyeon-113z', 2606),
    ('ever01-jiyeon-114z', 2505),
    ('ever01-jiyeon-115z', 2572),
    ('ever01-jiyeon-116z', 2524),
    ('ever01-jiyeon-117z', 3906),
    ('ever01-jiyeon-118z', 3940),
    ('ever01-jiyeon-119z', 3916),
    ('ever01-jiyeon-120z', 3997),
    ('ever01-jiyeon-201z', 692),
    ('ever01-jiyeon-202z', 736),
    ('ever01-jiyeon-203z', 742),
    ('ever01-jiyeon-205z', 1317),
    ('ever01-jiyeon-305a', 216),
    ('ever01-jiyeon-307a', 204),
    ('ever01-jiyeon-308a', 227),
    ('ever01-jiyeon-309a', 963),
    ('ever01-jiyeon-311z', 341),
    ('ever01-jiyeon-317z', 1343),
    ('ever01-jiyeon-318z', 1345),
    ('ever01-jiyeon-319z', 1410),
    ('ever01-jiyeon-320z', 1034),
    ('ever01-jiyeon-327a', 320),
    ('ever01-jiyeon-332z', 892),
    ('ever01-jiyeon-333z', 1018),
    ('ever01-jiyeon-335z', 1289),
    ('ever01-jiyeon-336z', 1290),
    ('ever01-jiyeon-339z', 664),
    ('ever01-jiyeon-340z', 684),
    ('ever01-jiyeon-341z', 774),
    ('ever01-jiyeon-356z', 1620),
    ('ever01-jiyeon-357z', 1496),
    ('ever01-joobin-101z', 3071),
    ('ever01-joobin-102z', 2980),
    ('ever01-joobin-103z', 2898),
    ('ever01-joobin-104z', 3037),
    ('ever01-joobin-105z', 2930),
    ('ever01-joobin-106z', 2998),
    ('ever01-joobin-107z', 3028),
    ('ever01-joobin-108z', 3037),
    ('ever01-joobin-109z', 2075),
    ('ever01-joobin-110z', 1996),
    ('ever01-joobin-111z', 2142),
    ('ever01-joobin-112z', 2065),
    ('ever01-joobin-113z', 2021),
    ('ever01-joobin-114z', 2082),
    ('ever01-joobin-115z', 1982),
    ('ever01-joobin-116z', 2018),
    ('ever01-joobin-117z', 2904),
    ('ever01-joobin-118z', 2994),
    ('ever01-joobin-119z', 2838),
    ('ever01-joobin-120z', 2870),
    ('ever01-joobin-201z', 592),
    ('ever01-joobin-202z', 561),
    ('ever01-joobin-203z', 538),
    ('ever01-joobin-204z', 602),
    ('ever01-joobin-206z', 875),
    ('ever01-joobin-304a', 34),
    ('ever01-joobin-305a', 170),
    ('ever01-joobin-306a', 196),
    ('ever01-joobin-307a', 195),
    ('ever01-joobin-308a', 183),
    ('ever01-joobin-309a', 843),
    ('ever01-joobin-312z', 1410),
    ('ever01-joobin-317z', 625),
    ('ever01-joobin-318z', 647),
    ('ever01-joobin-319z', 636),
    ('ever01-joobin-320z', 475),
    ('ever01-joobin-321z', 1078),
    ('ever01-joobin-327a', 287),
    ('ever01-joobin-328a', 939),
    ('ever01-joobin-329z', 250),
    ('ever01-joobin-332z', 840),
    ('ever01-joobin-333z', 907),
    ('ever01-joobin-335z', 652),
    ('ever01-joobin-336z', 662),
    ('ever01-joobin-339z', 548),
    ('ever01-joobin-340z', 600),
    ('ever01-joobin-341z', 679),
    ('ever01-joobin-356z', 1593),
    ('ever01-joobin-357z', 1450),
    ('ever01-kaede-100z', 2109),
    ('ever01-kaede-101z', 3453),
    ('ever01-kaede-102z', 3076),
    ('ever01-kaede-103z', 3163),
    ('ever01-kaede-104z', 3175),
    ('ever01-kaede-105z', 3221),
    ('ever01-kaede-106z', 3233),
    ('ever01-kaede-107z', 3174),
    ('ever01-kaede-108z', 3224),
    ('ever01-kaede-109z', 2152),
    ('ever01-kaede-110z', 2148),
    ('ever01-kaede-111z', 2025),
    ('ever01-kaede-112z', 1974),
    ('ever01-kaede-113z', 2036),
    ('ever01-kaede-114z', 2105),
    ('ever01-kaede-115z', 2061),
    ('ever01-kaede-116z', 2042),
    ('ever01-kaede-117z', 3476),
    ('ever01-kaede-118z', 3486),
    ('ever01-kaede-119z', 3429),
    ('ever01-kaede-120z', 3452),
    ('ever01-kaede-201z', 575),
    ('ever01-kaede-202z', 646),
    ('ever01-kaede-203z', 515),
    ('ever01-kaede-204z', 534),
    ('ever01-kaede-206z', 1155),
    ('ever01-kaede-305a', 201),
    ('ever01-kaede-306a', 199),
    ('ever01-kaede-307a', 216),
    ('ever01-kaede-308a', 228),
    ('ever01-kaede-309a', 877),
    ('ever01-kaede-311z', 345)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'ever01-kaede-317z' THEN 874
    WHEN 'ever01-kaede-318z' THEN 894
    WHEN 'ever01-kaede-319z' THEN 929
    WHEN 'ever01-kaede-320z' THEN 645
    WHEN 'ever01-kaede-324a' THEN 653
    WHEN 'ever01-kaede-325a' THEN 807
    WHEN 'ever01-kaede-327a' THEN 336
    WHEN 'ever01-kaede-332z' THEN 905
    WHEN 'ever01-kaede-333z' THEN 1053
    WHEN 'ever01-kaede-334z' THEN 922
    WHEN 'ever01-kaede-338z' THEN 1438
    WHEN 'ever01-kaede-339z' THEN 719
    WHEN 'ever01-kaede-340z' THEN 731
    WHEN 'ever01-kaede-341z' THEN 853
    WHEN 'ever01-kaede-356z' THEN 1799
    WHEN 'ever01-kaede-357z' THEN 1850
    WHEN 'ever01-kaede-402z' THEN 62
    WHEN 'ever01-kotone-100z' THEN 2168
    WHEN 'ever01-kotone-101z' THEN 4529
    WHEN 'ever01-kotone-102z' THEN 4166
    WHEN 'ever01-kotone-103z' THEN 4321
    WHEN 'ever01-kotone-104z' THEN 4226
    WHEN 'ever01-kotone-105z' THEN 4223
    WHEN 'ever01-kotone-106z' THEN 4298
    WHEN 'ever01-kotone-107z' THEN 4220
    WHEN 'ever01-kotone-108z' THEN 4205
    WHEN 'ever01-kotone-109z' THEN 3491
    WHEN 'ever01-kotone-110z' THEN 3349
    WHEN 'ever01-kotone-111z' THEN 3250
    WHEN 'ever01-kotone-112z' THEN 3204
    WHEN 'ever01-kotone-113z' THEN 3256
    WHEN 'ever01-kotone-114z' THEN 3177
    WHEN 'ever01-kotone-115z' THEN 3306
    WHEN 'ever01-kotone-116z' THEN 3181
    WHEN 'ever01-kotone-117z' THEN 4219
    WHEN 'ever01-kotone-118z' THEN 4067
    WHEN 'ever01-kotone-119z' THEN 4161
    WHEN 'ever01-kotone-120z' THEN 4098
    WHEN 'ever01-kotone-201z' THEN 784
    WHEN 'ever01-kotone-202z' THEN 770
    WHEN 'ever01-kotone-203z' THEN 791
    WHEN 'ever01-kotone-204z' THEN 752
    WHEN 'ever01-kotone-301a' THEN 734
    WHEN 'ever01-kotone-302a' THEN 598
    WHEN 'ever01-kotone-303a' THEN 515
    WHEN 'ever01-kotone-305a' THEN 279
    WHEN 'ever01-kotone-306a' THEN 219
    WHEN 'ever01-kotone-308a' THEN 274
    WHEN 'ever01-kotone-309a' THEN 913
    WHEN 'ever01-kotone-310z' THEN 2278
    WHEN 'ever01-kotone-311z' THEN 331
    WHEN 'ever01-kotone-315z' THEN 1321
    WHEN 'ever01-kotone-317z' THEN 1402
    WHEN 'ever01-kotone-318z' THEN 1406
    WHEN 'ever01-kotone-319z' THEN 1470
    WHEN 'ever01-kotone-320z' THEN 1022
    WHEN 'ever01-kotone-326a' THEN 743
    WHEN 'ever01-kotone-327a' THEN 346
    WHEN 'ever01-kotone-332z' THEN 981
    WHEN 'ever01-kotone-333z' THEN 1097
    WHEN 'ever01-kotone-339z' THEN 710
    WHEN 'ever01-kotone-340z' THEN 699
    WHEN 'ever01-kotone-341z' THEN 837
    WHEN 'ever01-kotone-356z' THEN 1703
    WHEN 'ever01-kotone-357z' THEN 1744
    WHEN 'ever01-lynn-101z' THEN 3875
    WHEN 'ever01-lynn-102z' THEN 3709
    WHEN 'ever01-lynn-103z' THEN 3699
    WHEN 'ever01-lynn-104z' THEN 3677
    WHEN 'ever01-lynn-105z' THEN 3707
    WHEN 'ever01-lynn-106z' THEN 3693
    WHEN 'ever01-lynn-107z' THEN 3676
    WHEN 'ever01-lynn-108z' THEN 3756
    WHEN 'ever01-lynn-109z' THEN 2785
    WHEN 'ever01-lynn-110z' THEN 2694
    WHEN 'ever01-lynn-111z' THEN 2646
    WHEN 'ever01-lynn-112z' THEN 2777
    WHEN 'ever01-lynn-113z' THEN 2680
    WHEN 'ever01-lynn-114z' THEN 2788
    WHEN 'ever01-lynn-115z' THEN 2699
    WHEN 'ever01-lynn-116z' THEN 2710
    WHEN 'ever01-lynn-117z' THEN 3286
    WHEN 'ever01-lynn-118z' THEN 3189
    WHEN 'ever01-lynn-119z' THEN 3338
    WHEN 'ever01-lynn-120z' THEN 3212
    WHEN 'ever01-lynn-201z' THEN 576
    WHEN 'ever01-lynn-202z' THEN 553
    WHEN 'ever01-lynn-203z' THEN 524
    WHEN 'ever01-lynn-204z' THEN 541
    WHEN 'ever01-lynn-205z' THEN 946
    WHEN 'ever01-lynn-206z' THEN 977
    WHEN 'ever01-lynn-305a' THEN 194
    WHEN 'ever01-lynn-306a' THEN 196
    WHEN 'ever01-lynn-307a' THEN 201
    WHEN 'ever01-lynn-308a' THEN 219
    WHEN 'ever01-lynn-309a' THEN 981
    WHEN 'ever01-lynn-311z' THEN 327
    WHEN 'ever01-lynn-317z' THEN 900
    WHEN 'ever01-lynn-318z' THEN 813
    WHEN 'ever01-lynn-319z' THEN 919
    WHEN 'ever01-lynn-320z' THEN 625
    WHEN 'ever01-lynn-321z' THEN 1191
    WHEN 'ever01-lynn-327a' THEN 337
    WHEN 'ever01-lynn-330z' THEN 1472
    WHEN 'ever01-lynn-331z' THEN 1592
    WHEN 'ever01-lynn-332z' THEN 955
    WHEN 'ever01-lynn-333z' THEN 1037
    WHEN 'ever01-lynn-335z' THEN 1174
    WHEN 'ever01-lynn-336z' THEN 1150
    WHEN 'ever01-lynn-339z' THEN 691
    WHEN 'ever01-lynn-340z' THEN 677
    WHEN 'ever01-lynn-341z' THEN 874
    WHEN 'ever01-lynn-345a' THEN 262
    WHEN 'ever01-lynn-356z' THEN 1670
    WHEN 'ever01-lynn-357z' THEN 1713
    WHEN 'ever01-mayu-101z' THEN 4446
    WHEN 'ever01-mayu-102z' THEN 3786
    WHEN 'ever01-mayu-103z' THEN 3871
    WHEN 'ever01-mayu-104z' THEN 3724
    WHEN 'ever01-mayu-105z' THEN 3725
    WHEN 'ever01-mayu-106z' THEN 3767
    WHEN 'ever01-mayu-107z' THEN 3838
    WHEN 'ever01-mayu-108z' THEN 3786
    WHEN 'ever01-mayu-109z' THEN 2856
    WHEN 'ever01-mayu-110z' THEN 2707
    WHEN 'ever01-mayu-111z' THEN 2685
    WHEN 'ever01-mayu-112z' THEN 2738
    WHEN 'ever01-mayu-113z' THEN 2669
    WHEN 'ever01-mayu-114z' THEN 2733
    WHEN 'ever01-mayu-115z' THEN 2707
    WHEN 'ever01-mayu-116z' THEN 2680
    WHEN 'ever01-mayu-117z' THEN 3540
    WHEN 'ever01-mayu-118z' THEN 3321
    WHEN 'ever01-mayu-119z' THEN 3370
    WHEN 'ever01-mayu-120z' THEN 3149
    WHEN 'ever01-mayu-201z' THEN 644
    WHEN 'ever01-mayu-202z' THEN 615
    WHEN 'ever01-mayu-203z' THEN 570
    WHEN 'ever01-mayu-204z' THEN 575
    WHEN 'ever01-mayu-206z' THEN 950
    WHEN 'ever01-mayu-301a' THEN 655
    WHEN 'ever01-mayu-302a' THEN 592
    WHEN 'ever01-mayu-303a' THEN 447
    WHEN 'ever01-mayu-305a' THEN 227
    WHEN 'ever01-mayu-306a' THEN 252
    WHEN 'ever01-mayu-307a' THEN 265
    WHEN 'ever01-mayu-308a' THEN 234
    WHEN 'ever01-mayu-309a' THEN 873
    WHEN 'ever01-mayu-315z' THEN 1405
    WHEN 'ever01-mayu-317z' THEN 909
    WHEN 'ever01-mayu-318z' THEN 899
    WHEN 'ever01-mayu-319z' THEN 965
    WHEN 'ever01-mayu-320z' THEN 682
    WHEN 'ever01-mayu-326a' THEN 755
    WHEN 'ever01-mayu-327a' THEN 319
    WHEN 'ever01-mayu-332z' THEN 934
    WHEN 'ever01-mayu-333z' THEN 1113
    WHEN 'ever01-mayu-339z' THEN 715
    WHEN 'ever01-mayu-340z' THEN 680
    WHEN 'ever01-mayu-341z' THEN 884
    WHEN 'ever01-mayu-356z' THEN 1723
    WHEN 'ever01-mayu-357z' THEN 1773
    WHEN 'ever01-mayu-401a' THEN 640
    WHEN 'ever01-nakyoung-100z' THEN 2304
    WHEN 'ever01-nakyoung-101z' THEN 5618
    WHEN 'ever01-nakyoung-102z' THEN 4864
    WHEN 'ever01-nakyoung-103z' THEN 4922
    WHEN 'ever01-nakyoung-104z' THEN 4843
    WHEN 'ever01-nakyoung-105z' THEN 4897
    WHEN 'ever01-nakyoung-106z' THEN 4859
    WHEN 'ever01-nakyoung-107z' THEN 4926
    WHEN 'ever01-nakyoung-108z' THEN 4831
    WHEN 'ever01-nakyoung-109z' THEN 3814
    WHEN 'ever01-nakyoung-110z' THEN 3586
    WHEN 'ever01-nakyoung-111z' THEN 3704
    WHEN 'ever01-nakyoung-112z' THEN 3678
    WHEN 'ever01-nakyoung-113z' THEN 3745
    WHEN 'ever01-nakyoung-114z' THEN 3665
    WHEN 'ever01-nakyoung-115z' THEN 3624
    WHEN 'ever01-nakyoung-116z' THEN 3554
    WHEN 'ever01-nakyoung-117z' THEN 4498
    WHEN 'ever01-nakyoung-118z' THEN 4280
    WHEN 'ever01-nakyoung-119z' THEN 4448
    WHEN 'ever01-nakyoung-120z' THEN 4329
    WHEN 'ever01-nakyoung-201z' THEN 1016
    WHEN 'ever01-nakyoung-203z' THEN 919
    WHEN 'ever01-nakyoung-204z' THEN 902
    WHEN 'ever01-nakyoung-305a' THEN 219
    WHEN 'ever01-nakyoung-306a' THEN 210
    WHEN 'ever01-nakyoung-307a' THEN 167
    WHEN 'ever01-nakyoung-308a' THEN 190
    WHEN 'ever01-nakyoung-309a' THEN 988
    WHEN 'ever01-nakyoung-317z' THEN 2009
    WHEN 'ever01-nakyoung-318z' THEN 2036
    WHEN 'ever01-nakyoung-319z' THEN 2144
    WHEN 'ever01-nakyoung-320z' THEN 1529
    WHEN 'ever01-nakyoung-322a' THEN 1412
    WHEN 'ever01-nakyoung-324a' THEN 639
    WHEN 'ever01-nakyoung-326a' THEN 748
    WHEN 'ever01-nakyoung-327a' THEN 347
    WHEN 'ever01-nakyoung-328a' THEN 1008
    WHEN 'ever01-nakyoung-329z' THEN 296
    WHEN 'ever01-nakyoung-332z' THEN 937
    WHEN 'ever01-nakyoung-333z' THEN 1036
    WHEN 'ever01-nakyoung-338z' THEN 1361
    WHEN 'ever01-nakyoung-339z' THEN 738
    WHEN 'ever01-nakyoung-340z' THEN 711
    WHEN 'ever01-nakyoung-341z' THEN 830
    WHEN 'ever01-nakyoung-345a' THEN 251
    WHEN 'ever01-nakyoung-356z' THEN 1944
    WHEN 'ever01-nakyoung-357z' THEN 1975
    WHEN 'ever01-nien-101z' THEN 4528
    WHEN 'ever01-nien-102z' THEN 3787
    WHEN 'ever01-nien-103z' THEN 3834
    WHEN 'ever01-nien-104z' THEN 3809
    WHEN 'ever01-nien-105z' THEN 3731
    WHEN 'ever01-nien-106z' THEN 3962
    WHEN 'ever01-nien-107z' THEN 3719
    WHEN 'ever01-nien-108z' THEN 3865
    WHEN 'ever01-nien-109z' THEN 3072
    WHEN 'ever01-nien-110z' THEN 2931
    WHEN 'ever01-nien-111z' THEN 2956
    WHEN 'ever01-nien-112z' THEN 2880
    WHEN 'ever01-nien-113z' THEN 2915
    WHEN 'ever01-nien-114z' THEN 2827
    WHEN 'ever01-nien-115z' THEN 2986
    WHEN 'ever01-nien-116z' THEN 2897
    WHEN 'ever01-nien-117z' THEN 3722
    WHEN 'ever01-nien-118z' THEN 3584
    WHEN 'ever01-nien-119z' THEN 3535
    WHEN 'ever01-nien-120z' THEN 3489
    WHEN 'ever01-nien-201z' THEN 647
    WHEN 'ever01-nien-202z' THEN 685
    WHEN 'ever01-nien-204z' THEN 659
    WHEN 'ever01-nien-206z' THEN 1058
    WHEN 'ever01-nien-305a' THEN 215
    WHEN 'ever01-nien-306a' THEN 210
    WHEN 'ever01-nien-307a' THEN 198
    WHEN 'ever01-nien-308a' THEN 202
    WHEN 'ever01-nien-309a' THEN 918
    WHEN 'ever01-nien-310z' THEN 2914
    WHEN 'ever01-nien-311z' THEN 313
    WHEN 'ever01-nien-313z' THEN 1719
    WHEN 'ever01-nien-314z' THEN 1622
    WHEN 'ever01-nien-316z' THEN 148
    WHEN 'ever01-nien-317z' THEN 1089
    WHEN 'ever01-nien-318z' THEN 1037
    WHEN 'ever01-nien-319z' THEN 1031
    WHEN 'ever01-nien-320z' THEN 803
    WHEN 'ever01-nien-325a' THEN 786
    WHEN 'ever01-nien-327a' THEN 333
    WHEN 'ever01-nien-328a' THEN 999
    WHEN 'ever01-nien-329z' THEN 290
    WHEN 'ever01-nien-332z' THEN 951
    WHEN 'ever01-nien-333z' THEN 1058
    WHEN 'ever01-nien-334z' THEN 946
    WHEN 'ever01-nien-339z' THEN 741
    WHEN 'ever01-nien-340z' THEN 706
    WHEN 'ever01-nien-341z' THEN 850
    WHEN 'ever01-nien-346a' THEN 286
    WHEN 'ever01-nien-356z' THEN 1911
    WHEN 'ever01-nien-357z' THEN 1961
    WHEN 'ever01-seoah-101z' THEN 3788
    WHEN 'ever01-seoah-102z' THEN 3616
    WHEN 'ever01-seoah-103z' THEN 3675
    WHEN 'ever01-seoah-104z' THEN 3709
    WHEN 'ever01-seoah-105z' THEN 3568
    WHEN 'ever01-seoah-106z' THEN 3678
    WHEN 'ever01-seoah-107z' THEN 3643
    WHEN 'ever01-seoah-108z' THEN 3634
    WHEN 'ever01-seoah-109z' THEN 2645
    WHEN 'ever01-seoah-110z' THEN 2651
    WHEN 'ever01-seoah-111z' THEN 2496
    WHEN 'ever01-seoah-112z' THEN 2643
    WHEN 'ever01-seoah-113z' THEN 2633
    WHEN 'ever01-seoah-114z' THEN 2544
    WHEN 'ever01-seoah-115z' THEN 2627
    WHEN 'ever01-seoah-116z' THEN 2646
    WHEN 'ever01-seoah-117z' THEN 3153
    WHEN 'ever01-seoah-118z' THEN 3210
    WHEN 'ever01-seoah-119z' THEN 3095
    WHEN 'ever01-seoah-120z' THEN 3141
    WHEN 'ever01-seoah-201z' THEN 584
    WHEN 'ever01-seoah-202z' THEN 539
    WHEN 'ever01-seoah-203z' THEN 512
    WHEN 'ever01-seoah-305a' THEN 181
    WHEN 'ever01-seoah-306a' THEN 202
    WHEN 'ever01-seoah-307a' THEN 187
    WHEN 'ever01-seoah-308a' THEN 205
    WHEN 'ever01-seoah-309a' THEN 869
    WHEN 'ever01-seoah-317z' THEN 837
    WHEN 'ever01-seoah-318z' THEN 773
    WHEN 'ever01-seoah-319z' THEN 840
    WHEN 'ever01-seoah-320z' THEN 574
    WHEN 'ever01-seoah-327a' THEN 327
    WHEN 'ever01-seoah-328a' THEN 970
    WHEN 'ever01-seoah-329z' THEN 262
    WHEN 'ever01-seoah-332z' THEN 971
    WHEN 'ever01-seoah-333z' THEN 1067
    WHEN 'ever01-seoah-335z' THEN 1173
    WHEN 'ever01-seoah-336z' THEN 1204
    WHEN 'ever01-seoah-339z' THEN 692
    WHEN 'ever01-seoah-340z' THEN 728
    WHEN 'ever01-seoah-341z' THEN 820
    WHEN 'ever01-seoah-346a' THEN 251
    WHEN 'ever01-seoah-356z' THEN 1655
    WHEN 'ever01-seoah-357z' THEN 1701
    WHEN 'ever01-seoyeon-100z' THEN 2423
    WHEN 'ever01-seoyeon-101z' THEN 5828
    WHEN 'ever01-seoyeon-102z' THEN 5271
    WHEN 'ever01-seoyeon-103z' THEN 5307
    WHEN 'ever01-seoyeon-104z' THEN 5289
    WHEN 'ever01-seoyeon-105z' THEN 5277
    WHEN 'ever01-seoyeon-106z' THEN 5224
    WHEN 'ever01-seoyeon-107z' THEN 5360
    WHEN 'ever01-seoyeon-108z' THEN 5335
    WHEN 'ever01-seoyeon-109z' THEN 4351
    WHEN 'ever01-seoyeon-110z' THEN 4153
    WHEN 'ever01-seoyeon-111z' THEN 3986
    WHEN 'ever01-seoyeon-112z' THEN 4025
    WHEN 'ever01-seoyeon-113z' THEN 4126
    WHEN 'ever01-seoyeon-114z' THEN 4030
    WHEN 'ever01-seoyeon-115z' THEN 4124
    WHEN 'ever01-seoyeon-116z' THEN 3976
    WHEN 'ever01-seoyeon-117z' THEN 5149
    WHEN 'ever01-seoyeon-118z' THEN 5047
    WHEN 'ever01-seoyeon-119z' THEN 4909
    WHEN 'ever01-seoyeon-120z' THEN 5111
    WHEN 'ever01-seoyeon-201z' THEN 1107
    WHEN 'ever01-seoyeon-202z' THEN 1194
    WHEN 'ever01-seoyeon-204z' THEN 1039
    WHEN 'ever01-seoyeon-205z' THEN 1599
    WHEN 'ever01-seoyeon-206z' THEN 1634
    WHEN 'ever01-seoyeon-305a' THEN 202
    WHEN 'ever01-seoyeon-306a' THEN 198
    WHEN 'ever01-seoyeon-307a' THEN 180
    WHEN 'ever01-seoyeon-308a' THEN 213
    WHEN 'ever01-seoyeon-309a' THEN 931
    WHEN 'ever01-seoyeon-312z' THEN 1715
    WHEN 'ever01-seoyeon-317z' THEN 2626
    WHEN 'ever01-seoyeon-318z' THEN 2528
    WHEN 'ever01-seoyeon-319z' THEN 2585
    WHEN 'ever01-seoyeon-320z' THEN 1820
    WHEN 'ever01-seoyeon-323a' THEN 985
    WHEN 'ever01-seoyeon-324a' THEN 671
    WHEN 'ever01-seoyeon-325a' THEN 801
    WHEN 'ever01-seoyeon-327a' THEN 342
    WHEN 'ever01-seoyeon-328a' THEN 1004
    WHEN 'ever01-seoyeon-329z' THEN 301
    WHEN 'ever01-seoyeon-332z' THEN 944
    WHEN 'ever01-seoyeon-333z' THEN 1141
    WHEN 'ever01-seoyeon-338z' THEN 1373
    WHEN 'ever01-seoyeon-339z' THEN 676
    WHEN 'ever01-seoyeon-340z' THEN 680
    WHEN 'ever01-seoyeon-341z' THEN 806
    WHEN 'ever01-seoyeon-345a' THEN 284
    WHEN 'ever01-seoyeon-356z' THEN 2664
    WHEN 'ever01-seoyeon-357z' THEN 2721
    WHEN 'ever01-shion-100z' THEN 2150
    WHEN 'ever01-shion-101z' THEN 3975
    WHEN 'ever01-shion-102z' THEN 3904
    WHEN 'ever01-shion-103z' THEN 4000
    WHEN 'ever01-shion-104z' THEN 3943
    WHEN 'ever01-shion-105z' THEN 3732
    WHEN 'ever01-shion-106z' THEN 3822
    WHEN 'ever01-shion-107z' THEN 3858
    WHEN 'ever01-shion-108z' THEN 3817
    WHEN 'ever01-shion-109z' THEN 2684
    WHEN 'ever01-shion-110z' THEN 2567
    WHEN 'ever01-shion-111z' THEN 2546
    WHEN 'ever01-shion-112z' THEN 2614
    WHEN 'ever01-shion-113z' THEN 2625
    WHEN 'ever01-shion-114z' THEN 2600
    WHEN 'ever01-shion-115z' THEN 2590
    WHEN 'ever01-shion-116z' THEN 2572
    WHEN 'ever01-shion-117z' THEN 3113
    WHEN 'ever01-shion-118z' THEN 2998
    WHEN 'ever01-shion-119z' THEN 3060
    WHEN 'ever01-shion-120z' THEN 3114
    WHEN 'ever01-shion-201z' THEN 637
    WHEN 'ever01-shion-202z' THEN 634
    WHEN 'ever01-shion-203z' THEN 506
    WHEN 'ever01-shion-204z' THEN 548
    WHEN 'ever01-shion-206z' THEN 859
    WHEN 'ever01-shion-301a' THEN 661
    WHEN 'ever01-shion-302a' THEN 533
    WHEN 'ever01-shion-303a' THEN 466
    WHEN 'ever01-shion-305a' THEN 269
    WHEN 'ever01-shion-306a' THEN 291
    WHEN 'ever01-shion-307a' THEN 259
    WHEN 'ever01-shion-308a' THEN 273
    WHEN 'ever01-shion-309a' THEN 898
    WHEN 'ever01-shion-315z' THEN 1375
    WHEN 'ever01-shion-317z' THEN 870
    WHEN 'ever01-shion-318z' THEN 886
    WHEN 'ever01-shion-319z' THEN 904
    WHEN 'ever01-shion-320z' THEN 633
    WHEN 'ever01-shion-321z' THEN 1231
    WHEN 'ever01-shion-327a' THEN 332
    WHEN 'ever01-shion-330z' THEN 1494
    WHEN 'ever01-shion-331z' THEN 1631
    WHEN 'ever01-shion-332z' THEN 906
    WHEN 'ever01-shion-333z' THEN 1031
    WHEN 'ever01-shion-335z' THEN 1309
    WHEN 'ever01-shion-336z' THEN 1284
    WHEN 'ever01-shion-339z' THEN 721
    WHEN 'ever01-shion-340z' THEN 723
    WHEN 'ever01-shion-341z' THEN 803
    WHEN 'ever01-shion-346a' THEN 250
    WHEN 'ever01-shion-356z' THEN 1627
    WHEN 'ever01-shion-357z' THEN 1677
    WHEN 'ever01-sohyun-100z' THEN 2209
    WHEN 'ever01-sohyun-101z' THEN 4787
    WHEN 'ever01-sohyun-102z' THEN 4429
    WHEN 'ever01-sohyun-103z' THEN 4196
    WHEN 'ever01-sohyun-104z' THEN 4261
    WHEN 'ever01-sohyun-105z' THEN 4212
    WHEN 'ever01-sohyun-106z' THEN 4239
    WHEN 'ever01-sohyun-107z' THEN 4256
    WHEN 'ever01-sohyun-108z' THEN 4271
    WHEN 'ever01-sohyun-109z' THEN 3475
    WHEN 'ever01-sohyun-110z' THEN 3422
    WHEN 'ever01-sohyun-111z' THEN 3346
    WHEN 'ever01-sohyun-112z' THEN 3344
    WHEN 'ever01-sohyun-113z' THEN 3211
    WHEN 'ever01-sohyun-114z' THEN 3344
    WHEN 'ever01-sohyun-115z' THEN 3370
    WHEN 'ever01-sohyun-116z' THEN 3304
    WHEN 'ever01-sohyun-117z' THEN 4239
    WHEN 'ever01-sohyun-118z' THEN 4095
    WHEN 'ever01-sohyun-119z' THEN 4160
    WHEN 'ever01-sohyun-120z' THEN 4147
    WHEN 'ever01-sohyun-201z' THEN 776
    WHEN 'ever01-sohyun-202z' THEN 741
    WHEN 'ever01-sohyun-203z' THEN 751
    WHEN 'ever01-sohyun-204z' THEN 759
    WHEN 'ever01-sohyun-206z' THEN 1210
    WHEN 'ever01-sohyun-304a' THEN 31
    WHEN 'ever01-sohyun-305a' THEN 203
    WHEN 'ever01-sohyun-306a' THEN 215
    WHEN 'ever01-sohyun-307a' THEN 207
    WHEN 'ever01-sohyun-308a' THEN 180
    WHEN 'ever01-sohyun-309a' THEN 905
    WHEN 'ever01-sohyun-310z' THEN 2283
    WHEN 'ever01-sohyun-311z' THEN 329
    WHEN 'ever01-sohyun-317z' THEN 1559
    WHEN 'ever01-sohyun-318z' THEN 1458
    WHEN 'ever01-sohyun-319z' THEN 1481
    WHEN 'ever01-sohyun-320z' THEN 1023
    WHEN 'ever01-sohyun-325a' THEN 806
    WHEN 'ever01-sohyun-327a' THEN 342
    WHEN 'ever01-sohyun-332z' THEN 973
    WHEN 'ever01-sohyun-333z' THEN 1029
    WHEN 'ever01-sohyun-339z' THEN 745
    WHEN 'ever01-sohyun-340z' THEN 698
    WHEN 'ever01-sohyun-341z' THEN 849
    WHEN 'ever01-sohyun-356z' THEN 1808
    WHEN 'ever01-sohyun-357z' THEN 1844
    WHEN 'ever01-soomin-101z' THEN 5168
    WHEN 'ever01-soomin-102z' THEN 4375
    WHEN 'ever01-soomin-103z' THEN 4362
    WHEN 'ever01-soomin-104z' THEN 4248
    WHEN 'ever01-soomin-105z' THEN 4377
    WHEN 'ever01-soomin-106z' THEN 4280
    WHEN 'ever01-soomin-107z' THEN 4321
    WHEN 'ever01-soomin-108z' THEN 4377
    WHEN 'ever01-soomin-109z' THEN 2971
    WHEN 'ever01-soomin-110z' THEN 2815
    WHEN 'ever01-soomin-111z' THEN 2870
    WHEN 'ever01-soomin-112z' THEN 2825
    WHEN 'ever01-soomin-113z' THEN 2719
    WHEN 'ever01-soomin-114z' THEN 2757
    WHEN 'ever01-soomin-115z' THEN 2913
    WHEN 'ever01-soomin-116z' THEN 2802
    WHEN 'ever01-soomin-117z' THEN 3588
    WHEN 'ever01-soomin-118z' THEN 3333
    WHEN 'ever01-soomin-119z' THEN 3360
    WHEN 'ever01-soomin-120z' THEN 3310
    WHEN 'ever01-soomin-201z' THEN 789
    WHEN 'ever01-soomin-202z' THEN 732
    WHEN 'ever01-soomin-203z' THEN 612
    WHEN 'ever01-soomin-204z' THEN 579
    WHEN 'ever01-soomin-206z' THEN 959
    WHEN 'ever01-soomin-301a' THEN 712
    WHEN 'ever01-soomin-302a' THEN 522
    WHEN 'ever01-soomin-303a' THEN 421
    WHEN 'ever01-soomin-305a' THEN 245
    WHEN 'ever01-soomin-306a' THEN 249
    WHEN 'ever01-soomin-307a' THEN 251
    WHEN 'ever01-soomin-308a' THEN 273
    WHEN 'ever01-soomin-309a' THEN 902
    WHEN 'ever01-soomin-315z' THEN 1395
    WHEN 'ever01-soomin-317z' THEN 964
    WHEN 'ever01-soomin-318z' THEN 944
    WHEN 'ever01-soomin-319z' THEN 952
    WHEN 'ever01-soomin-320z' THEN 699
    WHEN 'ever01-soomin-323a' THEN 986
    WHEN 'ever01-soomin-324a' THEN 647
    WHEN 'ever01-soomin-326a' THEN 736
    WHEN 'ever01-soomin-327a' THEN 322
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('ever01-kaede-317z', 835),
    ('ever01-kaede-318z', 844),
    ('ever01-kaede-319z', 869),
    ('ever01-kaede-320z', 632),
    ('ever01-kaede-324a', 626),
    ('ever01-kaede-325a', 768),
    ('ever01-kaede-327a', 321),
    ('ever01-kaede-332z', 856),
    ('ever01-kaede-333z', 969),
    ('ever01-kaede-334z', 846),
    ('ever01-kaede-338z', 1247),
    ('ever01-kaede-339z', 634),
    ('ever01-kaede-340z', 649),
    ('ever01-kaede-341z', 733),
    ('ever01-kaede-356z', 1718),
    ('ever01-kaede-357z', 1600),
    ('ever01-kaede-402z', 61),
    ('ever01-kotone-100z', 2166),
    ('ever01-kotone-101z', 3871),
    ('ever01-kotone-102z', 3536),
    ('ever01-kotone-103z', 3672),
    ('ever01-kotone-104z', 3635),
    ('ever01-kotone-105z', 3646),
    ('ever01-kotone-106z', 3707),
    ('ever01-kotone-107z', 3596),
    ('ever01-kotone-108z', 3586),
    ('ever01-kotone-109z', 2865),
    ('ever01-kotone-110z', 2728),
    ('ever01-kotone-111z', 2652),
    ('ever01-kotone-112z', 2580),
    ('ever01-kotone-113z', 2636),
    ('ever01-kotone-114z', 2579),
    ('ever01-kotone-115z', 2722),
    ('ever01-kotone-116z', 2650),
    ('ever01-kotone-117z', 4003),
    ('ever01-kotone-118z', 3877),
    ('ever01-kotone-119z', 3941),
    ('ever01-kotone-120z', 3868),
    ('ever01-kotone-201z', 782),
    ('ever01-kotone-202z', 765),
    ('ever01-kotone-203z', 789),
    ('ever01-kotone-204z', 749),
    ('ever01-kotone-301a', 719),
    ('ever01-kotone-302a', 569),
    ('ever01-kotone-303a', 503),
    ('ever01-kotone-305a', 272),
    ('ever01-kotone-306a', 216),
    ('ever01-kotone-308a', 265),
    ('ever01-kotone-309a', 898),
    ('ever01-kotone-310z', 2121),
    ('ever01-kotone-311z', 330),
    ('ever01-kotone-315z', 1219),
    ('ever01-kotone-317z', 1317),
    ('ever01-kotone-318z', 1335),
    ('ever01-kotone-319z', 1364),
    ('ever01-kotone-320z', 1003),
    ('ever01-kotone-326a', 716),
    ('ever01-kotone-327a', 339),
    ('ever01-kotone-332z', 933),
    ('ever01-kotone-333z', 1041),
    ('ever01-kotone-339z', 665),
    ('ever01-kotone-340z', 630),
    ('ever01-kotone-341z', 756),
    ('ever01-kotone-356z', 1678),
    ('ever01-kotone-357z', 1593),
    ('ever01-lynn-101z', 3175),
    ('ever01-lynn-102z', 3048),
    ('ever01-lynn-103z', 3022),
    ('ever01-lynn-104z', 3014),
    ('ever01-lynn-105z', 2980),
    ('ever01-lynn-106z', 2990),
    ('ever01-lynn-107z', 3013),
    ('ever01-lynn-108z', 3096),
    ('ever01-lynn-109z', 2129),
    ('ever01-lynn-110z', 2035),
    ('ever01-lynn-111z', 1969),
    ('ever01-lynn-112z', 2111),
    ('ever01-lynn-113z', 2040),
    ('ever01-lynn-114z', 2092),
    ('ever01-lynn-115z', 2023),
    ('ever01-lynn-116z', 2046),
    ('ever01-lynn-117z', 3067),
    ('ever01-lynn-118z', 2984),
    ('ever01-lynn-119z', 3096),
    ('ever01-lynn-120z', 3009),
    ('ever01-lynn-201z', 573),
    ('ever01-lynn-202z', 551),
    ('ever01-lynn-203z', 522),
    ('ever01-lynn-204z', 536),
    ('ever01-lynn-205z', 945),
    ('ever01-lynn-206z', 976),
    ('ever01-lynn-305a', 183),
    ('ever01-lynn-306a', 188),
    ('ever01-lynn-307a', 197),
    ('ever01-lynn-308a', 214),
    ('ever01-lynn-309a', 937),
    ('ever01-lynn-311z', 322),
    ('ever01-lynn-317z', 847),
    ('ever01-lynn-318z', 779),
    ('ever01-lynn-319z', 864),
    ('ever01-lynn-320z', 614),
    ('ever01-lynn-321z', 1072),
    ('ever01-lynn-327a', 321),
    ('ever01-lynn-330z', 1305),
    ('ever01-lynn-331z', 1408),
    ('ever01-lynn-332z', 891),
    ('ever01-lynn-333z', 969),
    ('ever01-lynn-335z', 1107),
    ('ever01-lynn-336z', 1065),
    ('ever01-lynn-339z', 620),
    ('ever01-lynn-340z', 615),
    ('ever01-lynn-341z', 773),
    ('ever01-lynn-345a', 260),
    ('ever01-lynn-356z', 1574),
    ('ever01-lynn-357z', 1461),
    ('ever01-mayu-101z', 3727),
    ('ever01-mayu-102z', 3113),
    ('ever01-mayu-103z', 3194),
    ('ever01-mayu-104z', 3111),
    ('ever01-mayu-105z', 3036),
    ('ever01-mayu-106z', 3113),
    ('ever01-mayu-107z', 3162),
    ('ever01-mayu-108z', 3123),
    ('ever01-mayu-109z', 2219),
    ('ever01-mayu-110z', 2076),
    ('ever01-mayu-111z', 2027),
    ('ever01-mayu-112z', 2064),
    ('ever01-mayu-113z', 2038),
    ('ever01-mayu-114z', 2091),
    ('ever01-mayu-115z', 2091),
    ('ever01-mayu-116z', 2034),
    ('ever01-mayu-117z', 3348),
    ('ever01-mayu-118z', 3122),
    ('ever01-mayu-119z', 3169),
    ('ever01-mayu-120z', 2987),
    ('ever01-mayu-201z', 639),
    ('ever01-mayu-202z', 613),
    ('ever01-mayu-203z', 569),
    ('ever01-mayu-204z', 571),
    ('ever01-mayu-206z', 949),
    ('ever01-mayu-301a', 631),
    ('ever01-mayu-302a', 557),
    ('ever01-mayu-303a', 420),
    ('ever01-mayu-305a', 222),
    ('ever01-mayu-306a', 248),
    ('ever01-mayu-307a', 258),
    ('ever01-mayu-308a', 232),
    ('ever01-mayu-309a', 845),
    ('ever01-mayu-315z', 1212),
    ('ever01-mayu-317z', 870),
    ('ever01-mayu-318z', 857),
    ('ever01-mayu-319z', 915),
    ('ever01-mayu-320z', 669),
    ('ever01-mayu-326a', 698),
    ('ever01-mayu-327a', 300),
    ('ever01-mayu-332z', 860),
    ('ever01-mayu-333z', 1026),
    ('ever01-mayu-339z', 635),
    ('ever01-mayu-340z', 602),
    ('ever01-mayu-341z', 761),
    ('ever01-mayu-356z', 1644),
    ('ever01-mayu-357z', 1517),
    ('ever01-mayu-401a', 632),
    ('ever01-nakyoung-100z', 2302),
    ('ever01-nakyoung-101z', 4996),
    ('ever01-nakyoung-102z', 4228),
    ('ever01-nakyoung-103z', 4330),
    ('ever01-nakyoung-104z', 4235),
    ('ever01-nakyoung-105z', 4264),
    ('ever01-nakyoung-106z', 4266),
    ('ever01-nakyoung-107z', 4281),
    ('ever01-nakyoung-108z', 4178),
    ('ever01-nakyoung-109z', 3219),
    ('ever01-nakyoung-110z', 2948),
    ('ever01-nakyoung-111z', 3096),
    ('ever01-nakyoung-112z', 3032),
    ('ever01-nakyoung-113z', 3089),
    ('ever01-nakyoung-114z', 3063),
    ('ever01-nakyoung-115z', 2959),
    ('ever01-nakyoung-116z', 3005),
    ('ever01-nakyoung-117z', 4305),
    ('ever01-nakyoung-118z', 4075),
    ('ever01-nakyoung-119z', 4265),
    ('ever01-nakyoung-120z', 4113),
    ('ever01-nakyoung-201z', 1013),
    ('ever01-nakyoung-203z', 918),
    ('ever01-nakyoung-204z', 899),
    ('ever01-nakyoung-305a', 217),
    ('ever01-nakyoung-306a', 205),
    ('ever01-nakyoung-307a', 165),
    ('ever01-nakyoung-308a', 188),
    ('ever01-nakyoung-309a', 973),
    ('ever01-nakyoung-317z', 1934),
    ('ever01-nakyoung-318z', 1955),
    ('ever01-nakyoung-319z', 2052),
    ('ever01-nakyoung-320z', 1502),
    ('ever01-nakyoung-322a', 1375),
    ('ever01-nakyoung-324a', 631),
    ('ever01-nakyoung-326a', 739),
    ('ever01-nakyoung-327a', 340),
    ('ever01-nakyoung-328a', 994),
    ('ever01-nakyoung-329z', 295),
    ('ever01-nakyoung-332z', 913),
    ('ever01-nakyoung-333z', 1009),
    ('ever01-nakyoung-338z', 1296),
    ('ever01-nakyoung-339z', 701),
    ('ever01-nakyoung-340z', 675),
    ('ever01-nakyoung-341z', 789),
    ('ever01-nakyoung-345a', 250),
    ('ever01-nakyoung-356z', 1920),
    ('ever01-nakyoung-357z', 1804),
    ('ever01-nien-101z', 3862),
    ('ever01-nien-102z', 3147),
    ('ever01-nien-103z', 3211),
    ('ever01-nien-104z', 3172),
    ('ever01-nien-105z', 3162),
    ('ever01-nien-106z', 3303),
    ('ever01-nien-107z', 3102),
    ('ever01-nien-108z', 3180),
    ('ever01-nien-109z', 2443),
    ('ever01-nien-110z', 2260),
    ('ever01-nien-111z', 2291),
    ('ever01-nien-112z', 2282),
    ('ever01-nien-113z', 2274),
    ('ever01-nien-114z', 2203),
    ('ever01-nien-115z', 2318),
    ('ever01-nien-116z', 2261),
    ('ever01-nien-117z', 3513),
    ('ever01-nien-118z', 3385),
    ('ever01-nien-119z', 3338),
    ('ever01-nien-120z', 3303),
    ('ever01-nien-201z', 642),
    ('ever01-nien-202z', 684),
    ('ever01-nien-204z', 654),
    ('ever01-nien-206z', 1057),
    ('ever01-nien-305a', 208),
    ('ever01-nien-306a', 209),
    ('ever01-nien-307a', 197),
    ('ever01-nien-308a', 200),
    ('ever01-nien-309a', 907),
    ('ever01-nien-310z', 2527),
    ('ever01-nien-311z', 312),
    ('ever01-nien-313z', 1557),
    ('ever01-nien-314z', 1500),
    ('ever01-nien-316z', 147),
    ('ever01-nien-317z', 1017),
    ('ever01-nien-318z', 969),
    ('ever01-nien-319z', 971),
    ('ever01-nien-320z', 782),
    ('ever01-nien-325a', 743),
    ('ever01-nien-327a', 317),
    ('ever01-nien-328a', 986),
    ('ever01-nien-329z', 287),
    ('ever01-nien-332z', 910),
    ('ever01-nien-333z', 1003),
    ('ever01-nien-334z', 865),
    ('ever01-nien-339z', 680),
    ('ever01-nien-340z', 652),
    ('ever01-nien-341z', 781),
    ('ever01-nien-346a', 285),
    ('ever01-nien-356z', 1856),
    ('ever01-nien-357z', 1758),
    ('ever01-seoah-101z', 3149),
    ('ever01-seoah-102z', 2935),
    ('ever01-seoah-103z', 3016),
    ('ever01-seoah-104z', 3015),
    ('ever01-seoah-105z', 2882),
    ('ever01-seoah-106z', 3029),
    ('ever01-seoah-107z', 2984),
    ('ever01-seoah-108z', 2971),
    ('ever01-seoah-109z', 1991),
    ('ever01-seoah-110z', 1980),
    ('ever01-seoah-111z', 1861),
    ('ever01-seoah-112z', 2001),
    ('ever01-seoah-113z', 1962),
    ('ever01-seoah-114z', 1943),
    ('ever01-seoah-115z', 1964),
    ('ever01-seoah-116z', 1961),
    ('ever01-seoah-117z', 2955),
    ('ever01-seoah-118z', 2995),
    ('ever01-seoah-119z', 2923),
    ('ever01-seoah-120z', 2967),
    ('ever01-seoah-201z', 578),
    ('ever01-seoah-202z', 538),
    ('ever01-seoah-203z', 510),
    ('ever01-seoah-305a', 178),
    ('ever01-seoah-306a', 201),
    ('ever01-seoah-307a', 185),
    ('ever01-seoah-308a', 201),
    ('ever01-seoah-309a', 840),
    ('ever01-seoah-317z', 757),
    ('ever01-seoah-318z', 719),
    ('ever01-seoah-319z', 762),
    ('ever01-seoah-320z', 564),
    ('ever01-seoah-327a', 304),
    ('ever01-seoah-328a', 932),
    ('ever01-seoah-329z', 254),
    ('ever01-seoah-332z', 865),
    ('ever01-seoah-333z', 969),
    ('ever01-seoah-335z', 1122),
    ('ever01-seoah-336z', 1166),
    ('ever01-seoah-339z', 620),
    ('ever01-seoah-340z', 609),
    ('ever01-seoah-341z', 724),
    ('ever01-seoah-346a', 250),
    ('ever01-seoah-356z', 1563),
    ('ever01-seoah-357z', 1409),
    ('ever01-seoyeon-100z', 2422),
    ('ever01-seoyeon-101z', 5194),
    ('ever01-seoyeon-102z', 4650),
    ('ever01-seoyeon-103z', 4664),
    ('ever01-seoyeon-104z', 4736),
    ('ever01-seoyeon-105z', 4676),
    ('ever01-seoyeon-106z', 4669),
    ('ever01-seoyeon-107z', 4771),
    ('ever01-seoyeon-108z', 4732),
    ('ever01-seoyeon-109z', 3747),
    ('ever01-seoyeon-110z', 3554),
    ('ever01-seoyeon-111z', 3379),
    ('ever01-seoyeon-112z', 3425),
    ('ever01-seoyeon-113z', 3572),
    ('ever01-seoyeon-114z', 3422),
    ('ever01-seoyeon-115z', 3492),
    ('ever01-seoyeon-116z', 3359),
    ('ever01-seoyeon-117z', 4837),
    ('ever01-seoyeon-118z', 4779),
    ('ever01-seoyeon-119z', 4643),
    ('ever01-seoyeon-120z', 4829),
    ('ever01-seoyeon-201z', 1105),
    ('ever01-seoyeon-202z', 1192),
    ('ever01-seoyeon-204z', 1036),
    ('ever01-seoyeon-205z', 1598),
    ('ever01-seoyeon-206z', 1633),
    ('ever01-seoyeon-305a', 201),
    ('ever01-seoyeon-306a', 195),
    ('ever01-seoyeon-307a', 176),
    ('ever01-seoyeon-308a', 210),
    ('ever01-seoyeon-309a', 924),
    ('ever01-seoyeon-312z', 1621),
    ('ever01-seoyeon-317z', 2447),
    ('ever01-seoyeon-318z', 2335),
    ('ever01-seoyeon-319z', 2450),
    ('ever01-seoyeon-320z', 1782),
    ('ever01-seoyeon-323a', 960),
    ('ever01-seoyeon-324a', 655),
    ('ever01-seoyeon-325a', 790),
    ('ever01-seoyeon-327a', 329),
    ('ever01-seoyeon-328a', 992),
    ('ever01-seoyeon-329z', 300),
    ('ever01-seoyeon-332z', 930),
    ('ever01-seoyeon-333z', 1123),
    ('ever01-seoyeon-338z', 1312),
    ('ever01-seoyeon-339z', 659),
    ('ever01-seoyeon-340z', 664),
    ('ever01-seoyeon-341z', 788),
    ('ever01-seoyeon-345a', 283),
    ('ever01-seoyeon-356z', 2596),
    ('ever01-seoyeon-357z', 2380),
    ('ever01-shion-100z', 2149),
    ('ever01-shion-101z', 3361),
    ('ever01-shion-102z', 3240),
    ('ever01-shion-103z', 3323),
    ('ever01-shion-104z', 3308),
    ('ever01-shion-105z', 3116),
    ('ever01-shion-106z', 3222),
    ('ever01-shion-107z', 3229),
    ('ever01-shion-108z', 3200),
    ('ever01-shion-109z', 1978),
    ('ever01-shion-110z', 1916),
    ('ever01-shion-111z', 1901),
    ('ever01-shion-112z', 1951),
    ('ever01-shion-113z', 1973),
    ('ever01-shion-114z', 1957),
    ('ever01-shion-115z', 1929),
    ('ever01-shion-116z', 1923),
    ('ever01-shion-117z', 2891),
    ('ever01-shion-118z', 2808),
    ('ever01-shion-119z', 2859),
    ('ever01-shion-120z', 2873),
    ('ever01-shion-201z', 631),
    ('ever01-shion-202z', 627),
    ('ever01-shion-203z', 501),
    ('ever01-shion-204z', 545),
    ('ever01-shion-206z', 858),
    ('ever01-shion-301a', 629),
    ('ever01-shion-302a', 502),
    ('ever01-shion-303a', 443),
    ('ever01-shion-305a', 264),
    ('ever01-shion-306a', 278),
    ('ever01-shion-307a', 244),
    ('ever01-shion-308a', 267),
    ('ever01-shion-309a', 853),
    ('ever01-shion-315z', 1176),
    ('ever01-shion-317z', 788),
    ('ever01-shion-318z', 821),
    ('ever01-shion-319z', 825),
    ('ever01-shion-320z', 592),
    ('ever01-shion-321z', 1121),
    ('ever01-shion-327a', 300),
    ('ever01-shion-330z', 1213),
    ('ever01-shion-331z', 1419),
    ('ever01-shion-332z', 833),
    ('ever01-shion-333z', 967),
    ('ever01-shion-335z', 1209),
    ('ever01-shion-336z', 1175),
    ('ever01-shion-339z', 619),
    ('ever01-shion-340z', 607),
    ('ever01-shion-341z', 674),
    ('ever01-shion-346a', 249),
    ('ever01-shion-356z', 1578),
    ('ever01-shion-357z', 1441),
    ('ever01-sohyun-100z', 2208),
    ('ever01-sohyun-101z', 4127),
    ('ever01-sohyun-102z', 3784),
    ('ever01-sohyun-103z', 3589),
    ('ever01-sohyun-104z', 3610),
    ('ever01-sohyun-105z', 3623),
    ('ever01-sohyun-106z', 3555),
    ('ever01-sohyun-107z', 3569),
    ('ever01-sohyun-108z', 3653),
    ('ever01-sohyun-109z', 2846),
    ('ever01-sohyun-110z', 2748),
    ('ever01-sohyun-111z', 2735),
    ('ever01-sohyun-112z', 2666),
    ('ever01-sohyun-113z', 2597),
    ('ever01-sohyun-114z', 2697),
    ('ever01-sohyun-115z', 2693),
    ('ever01-sohyun-116z', 2673),
    ('ever01-sohyun-117z', 4026),
    ('ever01-sohyun-118z', 3866),
    ('ever01-sohyun-119z', 3925),
    ('ever01-sohyun-120z', 3913),
    ('ever01-sohyun-201z', 773),
    ('ever01-sohyun-202z', 739),
    ('ever01-sohyun-203z', 745),
    ('ever01-sohyun-204z', 756),
    ('ever01-sohyun-206z', 1207),
    ('ever01-sohyun-304a', 30),
    ('ever01-sohyun-305a', 198),
    ('ever01-sohyun-306a', 210),
    ('ever01-sohyun-307a', 203),
    ('ever01-sohyun-308a', 177),
    ('ever01-sohyun-309a', 875),
    ('ever01-sohyun-310z', 2186),
    ('ever01-sohyun-311z', 327),
    ('ever01-sohyun-317z', 1489),
    ('ever01-sohyun-318z', 1379),
    ('ever01-sohyun-319z', 1381),
    ('ever01-sohyun-320z', 1011),
    ('ever01-sohyun-325a', 781),
    ('ever01-sohyun-327a', 329),
    ('ever01-sohyun-332z', 940),
    ('ever01-sohyun-333z', 972),
    ('ever01-sohyun-339z', 708),
    ('ever01-sohyun-340z', 659),
    ('ever01-sohyun-341z', 823),
    ('ever01-sohyun-356z', 1794),
    ('ever01-sohyun-357z', 1699),
    ('ever01-soomin-101z', 4471),
    ('ever01-soomin-102z', 3685),
    ('ever01-soomin-103z', 3685),
    ('ever01-soomin-104z', 3616),
    ('ever01-soomin-105z', 3698),
    ('ever01-soomin-106z', 3682),
    ('ever01-soomin-107z', 3675),
    ('ever01-soomin-108z', 3695),
    ('ever01-soomin-109z', 2327),
    ('ever01-soomin-110z', 2188),
    ('ever01-soomin-111z', 2218),
    ('ever01-soomin-112z', 2180),
    ('ever01-soomin-113z', 2095),
    ('ever01-soomin-114z', 2111),
    ('ever01-soomin-115z', 2209),
    ('ever01-soomin-116z', 2150),
    ('ever01-soomin-117z', 3393),
    ('ever01-soomin-118z', 3155),
    ('ever01-soomin-119z', 3170),
    ('ever01-soomin-120z', 3105),
    ('ever01-soomin-201z', 778),
    ('ever01-soomin-202z', 731),
    ('ever01-soomin-203z', 607),
    ('ever01-soomin-204z', 575),
    ('ever01-soomin-206z', 956),
    ('ever01-soomin-301a', 688),
    ('ever01-soomin-302a', 488),
    ('ever01-soomin-303a', 406),
    ('ever01-soomin-305a', 238),
    ('ever01-soomin-306a', 238),
    ('ever01-soomin-307a', 247),
    ('ever01-soomin-308a', 270),
    ('ever01-soomin-309a', 878),
    ('ever01-soomin-315z', 1234),
    ('ever01-soomin-317z', 909),
    ('ever01-soomin-318z', 884),
    ('ever01-soomin-319z', 906),
    ('ever01-soomin-320z', 686),
    ('ever01-soomin-323a', 936),
    ('ever01-soomin-324a', 630),
    ('ever01-soomin-326a', 699),
    ('ever01-soomin-327a', 306)
);

UPDATE objekt_mint_total
SET baseline_count = CASE slug
    WHEN 'ever01-soomin-330z' THEN 1437
    WHEN 'ever01-soomin-331z' THEN 1647
    WHEN 'ever01-soomin-332z' THEN 922
    WHEN 'ever01-soomin-333z' THEN 1004
    WHEN 'ever01-soomin-337z' THEN 699
    WHEN 'ever01-soomin-338z' THEN 1490
    WHEN 'ever01-soomin-339z' THEN 690
    WHEN 'ever01-soomin-340z' THEN 704
    WHEN 'ever01-soomin-341z' THEN 901
    WHEN 'ever01-soomin-356z' THEN 1962
    WHEN 'ever01-soomin-357z' THEN 2022
    WHEN 'ever01-sullin-100z' THEN 2120
    WHEN 'ever01-sullin-101z' THEN 3790
    WHEN 'ever01-sullin-102z' THEN 3506
    WHEN 'ever01-sullin-103z' THEN 3620
    WHEN 'ever01-sullin-104z' THEN 3620
    WHEN 'ever01-sullin-105z' THEN 3643
    WHEN 'ever01-sullin-106z' THEN 3667
    WHEN 'ever01-sullin-107z' THEN 3678
    WHEN 'ever01-sullin-108z' THEN 3638
    WHEN 'ever01-sullin-109z' THEN 2620
    WHEN 'ever01-sullin-110z' THEN 2531
    WHEN 'ever01-sullin-111z' THEN 2680
    WHEN 'ever01-sullin-112z' THEN 2551
    WHEN 'ever01-sullin-113z' THEN 2547
    WHEN 'ever01-sullin-114z' THEN 2592
    WHEN 'ever01-sullin-115z' THEN 2617
    WHEN 'ever01-sullin-116z' THEN 2629
    WHEN 'ever01-sullin-117z' THEN 3271
    WHEN 'ever01-sullin-118z' THEN 3278
    WHEN 'ever01-sullin-119z' THEN 3223
    WHEN 'ever01-sullin-120z' THEN 3159
    WHEN 'ever01-sullin-201z' THEN 567
    WHEN 'ever01-sullin-202z' THEN 549
    WHEN 'ever01-sullin-203z' THEN 513
    WHEN 'ever01-sullin-204z' THEN 582
    WHEN 'ever01-sullin-205z' THEN 957
    WHEN 'ever01-sullin-304a' THEN 32
    WHEN 'ever01-sullin-305a' THEN 200
    WHEN 'ever01-sullin-306a' THEN 203
    WHEN 'ever01-sullin-307a' THEN 204
    WHEN 'ever01-sullin-308a' THEN 194
    WHEN 'ever01-sullin-309a' THEN 857
    WHEN 'ever01-sullin-312z' THEN 1617
    WHEN 'ever01-sullin-317z' THEN 624
    WHEN 'ever01-sullin-318z' THEN 592
    WHEN 'ever01-sullin-319z' THEN 674
    WHEN 'ever01-sullin-320z' THEN 463
    WHEN 'ever01-sullin-327a' THEN 322
    WHEN 'ever01-sullin-328a' THEN 980
    WHEN 'ever01-sullin-329z' THEN 286
    WHEN 'ever01-sullin-332z' THEN 990
    WHEN 'ever01-sullin-333z' THEN 1092
    WHEN 'ever01-sullin-335z' THEN 1313
    WHEN 'ever01-sullin-336z' THEN 1247
    WHEN 'ever01-sullin-339z' THEN 711
    WHEN 'ever01-sullin-340z' THEN 693
    WHEN 'ever01-sullin-341z' THEN 820
    WHEN 'ever01-sullin-345a' THEN 243
    WHEN 'ever01-sullin-346a' THEN 269
    WHEN 'ever01-sullin-356z' THEN 1654
    WHEN 'ever01-sullin-357z' THEN 1709
    WHEN 'ever01-sullin-402z' THEN 58
    WHEN 'ever01-xinyu-100z' THEN 2145
    WHEN 'ever01-xinyu-101z' THEN 4415
    WHEN 'ever01-xinyu-102z' THEN 4045
    WHEN 'ever01-xinyu-103z' THEN 4019
    WHEN 'ever01-xinyu-104z' THEN 4072
    WHEN 'ever01-xinyu-105z' THEN 4033
    WHEN 'ever01-xinyu-106z' THEN 3941
    WHEN 'ever01-xinyu-107z' THEN 4051
    WHEN 'ever01-xinyu-108z' THEN 4124
    WHEN 'ever01-xinyu-109z' THEN 3293
    WHEN 'ever01-xinyu-110z' THEN 3090
    WHEN 'ever01-xinyu-111z' THEN 3152
    WHEN 'ever01-xinyu-112z' THEN 3124
    WHEN 'ever01-xinyu-113z' THEN 3179
    WHEN 'ever01-xinyu-114z' THEN 3152
    WHEN 'ever01-xinyu-115z' THEN 3181
    WHEN 'ever01-xinyu-116z' THEN 3145
    WHEN 'ever01-xinyu-117z' THEN 3808
    WHEN 'ever01-xinyu-118z' THEN 3586
    WHEN 'ever01-xinyu-119z' THEN 3735
    WHEN 'ever01-xinyu-120z' THEN 3651
    WHEN 'ever01-xinyu-201z' THEN 694
    WHEN 'ever01-xinyu-202z' THEN 724
    WHEN 'ever01-xinyu-203z' THEN 738
    WHEN 'ever01-xinyu-204z' THEN 706
    WHEN 'ever01-xinyu-205z' THEN 1067
    WHEN 'ever01-xinyu-206z' THEN 1065
    WHEN 'ever01-xinyu-305a' THEN 215
    WHEN 'ever01-xinyu-306a' THEN 229
    WHEN 'ever01-xinyu-307a' THEN 195
    WHEN 'ever01-xinyu-308a' THEN 186
    WHEN 'ever01-xinyu-309a' THEN 964
    WHEN 'ever01-xinyu-317z' THEN 1468
    WHEN 'ever01-xinyu-318z' THEN 1377
    WHEN 'ever01-xinyu-319z' THEN 1509
    WHEN 'ever01-xinyu-320z' THEN 1059
    WHEN 'ever01-xinyu-325a' THEN 802
    WHEN 'ever01-xinyu-327a' THEN 348
    WHEN 'ever01-xinyu-332z' THEN 907
    WHEN 'ever01-xinyu-333z' THEN 1092
    WHEN 'ever01-xinyu-339z' THEN 690
    WHEN 'ever01-xinyu-340z' THEN 678
    WHEN 'ever01-xinyu-341z' THEN 838
    WHEN 'ever01-xinyu-356z' THEN 1825
    WHEN 'ever01-xinyu-357z' THEN 1857
    WHEN 'ever01-yeonji-100z' THEN 2143
    WHEN 'ever01-yeonji-101z' THEN 4194
    WHEN 'ever01-yeonji-102z' THEN 3934
    WHEN 'ever01-yeonji-103z' THEN 3955
    WHEN 'ever01-yeonji-104z' THEN 4011
    WHEN 'ever01-yeonji-105z' THEN 3888
    WHEN 'ever01-yeonji-106z' THEN 3969
    WHEN 'ever01-yeonji-107z' THEN 3892
    WHEN 'ever01-yeonji-108z' THEN 3958
    WHEN 'ever01-yeonji-109z' THEN 2959
    WHEN 'ever01-yeonji-110z' THEN 2829
    WHEN 'ever01-yeonji-111z' THEN 2869
    WHEN 'ever01-yeonji-112z' THEN 2740
    WHEN 'ever01-yeonji-113z' THEN 2815
    WHEN 'ever01-yeonji-114z' THEN 2758
    WHEN 'ever01-yeonji-115z' THEN 2868
    WHEN 'ever01-yeonji-116z' THEN 2839
    WHEN 'ever01-yeonji-117z' THEN 3505
    WHEN 'ever01-yeonji-118z' THEN 3372
    WHEN 'ever01-yeonji-119z' THEN 3460
    WHEN 'ever01-yeonji-120z' THEN 3452
    WHEN 'ever01-yeonji-201z' THEN 641
    WHEN 'ever01-yeonji-202z' THEN 639
    WHEN 'ever01-yeonji-203z' THEN 589
    WHEN 'ever01-yeonji-204z' THEN 506
    WHEN 'ever01-yeonji-205z' THEN 961
    WHEN 'ever01-yeonji-206z' THEN 994
    WHEN 'ever01-yeonji-304a' THEN 33
    WHEN 'ever01-yeonji-305a' THEN 188
    WHEN 'ever01-yeonji-306a' THEN 202
    WHEN 'ever01-yeonji-307a' THEN 197
    WHEN 'ever01-yeonji-308a' THEN 201
    WHEN 'ever01-yeonji-309a' THEN 974
    WHEN 'ever01-yeonji-310z' THEN 2051
    WHEN 'ever01-yeonji-311z' THEN 350
    WHEN 'ever01-yeonji-317z' THEN 1090
    WHEN 'ever01-yeonji-318z' THEN 1028
    WHEN 'ever01-yeonji-319z' THEN 1027
    WHEN 'ever01-yeonji-320z' THEN 748
    WHEN 'ever01-yeonji-326a' THEN 727
    WHEN 'ever01-yeonji-327a' THEN 336
    WHEN 'ever01-yeonji-330z' THEN 1446
    WHEN 'ever01-yeonji-331z' THEN 1671
    WHEN 'ever01-yeonji-332z' THEN 910
    WHEN 'ever01-yeonji-333z' THEN 1048
    WHEN 'ever01-yeonji-339z' THEN 713
    WHEN 'ever01-yeonji-340z' THEN 729
    WHEN 'ever01-yeonji-341z' THEN 838
    WHEN 'ever01-yeonji-356z' THEN 1662
    WHEN 'ever01-yeonji-357z' THEN 1683
    WHEN 'ever01-yooyeon-100z' THEN 2281
    WHEN 'ever01-yooyeon-101z' THEN 6138
    WHEN 'ever01-yooyeon-102z' THEN 5367
    WHEN 'ever01-yooyeon-103z' THEN 5178
    WHEN 'ever01-yooyeon-104z' THEN 5215
    WHEN 'ever01-yooyeon-105z' THEN 5243
    WHEN 'ever01-yooyeon-106z' THEN 5159
    WHEN 'ever01-yooyeon-107z' THEN 5244
    WHEN 'ever01-yooyeon-108z' THEN 5355
    WHEN 'ever01-yooyeon-109z' THEN 4161
    WHEN 'ever01-yooyeon-110z' THEN 3881
    WHEN 'ever01-yooyeon-111z' THEN 3973
    WHEN 'ever01-yooyeon-112z' THEN 3864
    WHEN 'ever01-yooyeon-113z' THEN 3901
    WHEN 'ever01-yooyeon-114z' THEN 3926
    WHEN 'ever01-yooyeon-115z' THEN 3933
    WHEN 'ever01-yooyeon-116z' THEN 3960
    WHEN 'ever01-yooyeon-117z' THEN 5426
    WHEN 'ever01-yooyeon-118z' THEN 5020
    WHEN 'ever01-yooyeon-119z' THEN 5106
    WHEN 'ever01-yooyeon-120z' THEN 5149
    WHEN 'ever01-yooyeon-201z' THEN 1014
    WHEN 'ever01-yooyeon-202z' THEN 1069
    WHEN 'ever01-yooyeon-203z' THEN 931
    WHEN 'ever01-yooyeon-204z' THEN 962
    WHEN 'ever01-yooyeon-205z' THEN 1678
    WHEN 'ever01-yooyeon-301a' THEN 691
    WHEN 'ever01-yooyeon-302a' THEN 673
    WHEN 'ever01-yooyeon-303a' THEN 503
    WHEN 'ever01-yooyeon-305a' THEN 272
    WHEN 'ever01-yooyeon-306a' THEN 294
    WHEN 'ever01-yooyeon-307a' THEN 255
    WHEN 'ever01-yooyeon-308a' THEN 258
    WHEN 'ever01-yooyeon-309a' THEN 905
    WHEN 'ever01-yooyeon-311z' THEN 335
    WHEN 'ever01-yooyeon-315z' THEN 1425
    WHEN 'ever01-yooyeon-317z' THEN 2389
    WHEN 'ever01-yooyeon-318z' THEN 2373
    WHEN 'ever01-yooyeon-319z' THEN 2339
    WHEN 'ever01-yooyeon-320z' THEN 1732
    WHEN 'ever01-yooyeon-322a' THEN 1412
    WHEN 'ever01-yooyeon-324a' THEN 668
    WHEN 'ever01-yooyeon-326a' THEN 753
    WHEN 'ever01-yooyeon-327a' THEN 332
    WHEN 'ever01-yooyeon-332z' THEN 929
    WHEN 'ever01-yooyeon-333z' THEN 1071
    WHEN 'ever01-yooyeon-338z' THEN 1406
    WHEN 'ever01-yooyeon-339z' THEN 729
    WHEN 'ever01-yooyeon-340z' THEN 672
    WHEN 'ever01-yooyeon-341z' THEN 841
    WHEN 'ever01-yooyeon-356z' THEN 2461
    WHEN 'ever01-yooyeon-357z' THEN 2519
    WHEN 'ever01-yubin-100z' THEN 2266
    WHEN 'ever01-yubin-101z' THEN 4995
    WHEN 'ever01-yubin-102z' THEN 4177
    WHEN 'ever01-yubin-103z' THEN 4255
    WHEN 'ever01-yubin-104z' THEN 4239
    WHEN 'ever01-yubin-105z' THEN 4225
    WHEN 'ever01-yubin-106z' THEN 4221
    WHEN 'ever01-yubin-107z' THEN 4182
    WHEN 'ever01-yubin-108z' THEN 4058
    WHEN 'ever01-yubin-109z' THEN 3193
    WHEN 'ever01-yubin-110z' THEN 3065
    WHEN 'ever01-yubin-111z' THEN 3059
    WHEN 'ever01-yubin-112z' THEN 3164
    WHEN 'ever01-yubin-113z' THEN 2981
    WHEN 'ever01-yubin-114z' THEN 3036
    WHEN 'ever01-yubin-115z' THEN 2995
    WHEN 'ever01-yubin-116z' THEN 3064
    WHEN 'ever01-yubin-117z' THEN 3980
    WHEN 'ever01-yubin-118z' THEN 3836
    WHEN 'ever01-yubin-119z' THEN 3710
    WHEN 'ever01-yubin-120z' THEN 3795
    WHEN 'ever01-yubin-201z' THEN 766
    WHEN 'ever01-yubin-202z' THEN 778
    WHEN 'ever01-yubin-203z' THEN 726
    WHEN 'ever01-yubin-204z' THEN 656
    WHEN 'ever01-yubin-205z' THEN 1240
    WHEN 'ever01-yubin-305a' THEN 212
    WHEN 'ever01-yubin-306a' THEN 198
    WHEN 'ever01-yubin-307a' THEN 214
    WHEN 'ever01-yubin-308a' THEN 206
    WHEN 'ever01-yubin-309a' THEN 892
    WHEN 'ever01-yubin-311z' THEN 307
    WHEN 'ever01-yubin-317z' THEN 1405
    WHEN 'ever01-yubin-318z' THEN 1276
    WHEN 'ever01-yubin-319z' THEN 1342
    WHEN 'ever01-yubin-320z' THEN 996
    WHEN 'ever01-yubin-322a' THEN 1369
    WHEN 'ever01-yubin-324a' THEN 658
    WHEN 'ever01-yubin-325a' THEN 773
    WHEN 'ever01-yubin-327a' THEN 346
    WHEN 'ever01-yubin-332z' THEN 1026
    WHEN 'ever01-yubin-333z' THEN 1053
    WHEN 'ever01-yubin-338z' THEN 1472
    WHEN 'ever01-yubin-339z' THEN 730
    WHEN 'ever01-yubin-340z' THEN 712
    WHEN 'ever01-yubin-341z' THEN 841
    WHEN 'ever01-yubin-356z' THEN 1820
    WHEN 'ever01-yubin-357z' THEN 1849
    ELSE baseline_count
END
WHERE (slug, baseline_count) IN (
    ('ever01-soomin-330z', 1294),
    ('ever01-soomin-331z', 1478),
    ('ever01-soomin-332z', 861),
    ('ever01-soomin-333z', 938),
    ('ever01-soomin-337z', 629),
    ('ever01-soomin-338z', 1304),
    ('ever01-soomin-339z', 643),
    ('ever01-soomin-340z', 641),
    ('ever01-soomin-341z', 823),
    ('ever01-soomin-356z', 1891),
    ('ever01-soomin-357z', 1782),
    ('ever01-sullin-100z', 2119),
    ('ever01-sullin-101z', 3133),
    ('ever01-sullin-102z', 2848),
    ('ever01-sullin-103z', 2928),
    ('ever01-sullin-104z', 2998),
    ('ever01-sullin-105z', 2946),
    ('ever01-sullin-106z', 2970),
    ('ever01-sullin-107z', 2952),
    ('ever01-sullin-108z', 2924),
    ('ever01-sullin-109z', 1996),
    ('ever01-sullin-110z', 1931),
    ('ever01-sullin-111z', 1994),
    ('ever01-sullin-112z', 1935),
    ('ever01-sullin-113z', 1910),
    ('ever01-sullin-114z', 1974),
    ('ever01-sullin-115z', 1948),
    ('ever01-sullin-116z', 1959),
    ('ever01-sullin-117z', 3068),
    ('ever01-sullin-118z', 3080),
    ('ever01-sullin-119z', 3036),
    ('ever01-sullin-120z', 2967),
    ('ever01-sullin-201z', 559),
    ('ever01-sullin-202z', 539),
    ('ever01-sullin-203z', 508),
    ('ever01-sullin-204z', 577),
    ('ever01-sullin-205z', 955),
    ('ever01-sullin-304a', 31),
    ('ever01-sullin-305a', 195),
    ('ever01-sullin-306a', 194),
    ('ever01-sullin-307a', 202),
    ('ever01-sullin-308a', 184),
    ('ever01-sullin-309a', 818),
    ('ever01-sullin-312z', 1326),
    ('ever01-sullin-317z', 574),
    ('ever01-sullin-318z', 564),
    ('ever01-sullin-319z', 630),
    ('ever01-sullin-320z', 452),
    ('ever01-sullin-327a', 294),
    ('ever01-sullin-328a', 952),
    ('ever01-sullin-329z', 279),
    ('ever01-sullin-332z', 886),
    ('ever01-sullin-333z', 951),
    ('ever01-sullin-335z', 1233),
    ('ever01-sullin-336z', 1201),
    ('ever01-sullin-339z', 584),
    ('ever01-sullin-340z', 592),
    ('ever01-sullin-341z', 654),
    ('ever01-sullin-345a', 241),
    ('ever01-sullin-346a', 266),
    ('ever01-sullin-356z', 1511),
    ('ever01-sullin-357z', 1404),
    ('ever01-sullin-402z', 57),
    ('ever01-xinyu-100z', 2143),
    ('ever01-xinyu-101z', 3823),
    ('ever01-xinyu-102z', 3436),
    ('ever01-xinyu-103z', 3327),
    ('ever01-xinyu-104z', 3446),
    ('ever01-xinyu-105z', 3376),
    ('ever01-xinyu-106z', 3320),
    ('ever01-xinyu-107z', 3376),
    ('ever01-xinyu-108z', 3477),
    ('ever01-xinyu-109z', 2680),
    ('ever01-xinyu-110z', 2501),
    ('ever01-xinyu-111z', 2520),
    ('ever01-xinyu-112z', 2537),
    ('ever01-xinyu-113z', 2570),
    ('ever01-xinyu-114z', 2496),
    ('ever01-xinyu-115z', 2557),
    ('ever01-xinyu-116z', 2566),
    ('ever01-xinyu-117z', 3608),
    ('ever01-xinyu-118z', 3389),
    ('ever01-xinyu-119z', 3515),
    ('ever01-xinyu-120z', 3470),
    ('ever01-xinyu-201z', 691),
    ('ever01-xinyu-202z', 721),
    ('ever01-xinyu-203z', 724),
    ('ever01-xinyu-204z', 690),
    ('ever01-xinyu-205z', 1063),
    ('ever01-xinyu-206z', 1064),
    ('ever01-xinyu-305a', 213),
    ('ever01-xinyu-306a', 225),
    ('ever01-xinyu-307a', 194),
    ('ever01-xinyu-308a', 182),
    ('ever01-xinyu-309a', 939),
    ('ever01-xinyu-317z', 1418),
    ('ever01-xinyu-318z', 1324),
    ('ever01-xinyu-319z', 1438),
    ('ever01-xinyu-320z', 1048),
    ('ever01-xinyu-325a', 770),
    ('ever01-xinyu-327a', 334),
    ('ever01-xinyu-332z', 861),
    ('ever01-xinyu-333z', 1047),
    ('ever01-xinyu-339z', 659),
    ('ever01-xinyu-340z', 624),
    ('ever01-xinyu-341z', 796),
    ('ever01-xinyu-356z', 1783),
    ('ever01-xinyu-357z', 1651),
    ('ever01-yeonji-100z', 2142),
    ('ever01-yeonji-101z', 3548),
    ('ever01-yeonji-102z', 3256),
    ('ever01-yeonji-103z', 3328),
    ('ever01-yeonji-104z', 3340),
    ('ever01-yeonji-105z', 3226),
    ('ever01-yeonji-106z', 3309),
    ('ever01-yeonji-107z', 3221),
    ('ever01-yeonji-108z', 3263),
    ('ever01-yeonji-109z', 2276),
    ('ever01-yeonji-110z', 2142),
    ('ever01-yeonji-111z', 2200),
    ('ever01-yeonji-112z', 2133),
    ('ever01-yeonji-113z', 2168),
    ('ever01-yeonji-114z', 2163),
    ('ever01-yeonji-115z', 2225),
    ('ever01-yeonji-116z', 2196),
    ('ever01-yeonji-117z', 3272),
    ('ever01-yeonji-118z', 3156),
    ('ever01-yeonji-119z', 3232),
    ('ever01-yeonji-120z', 3244),
    ('ever01-yeonji-201z', 638),
    ('ever01-yeonji-202z', 636),
    ('ever01-yeonji-203z', 584),
    ('ever01-yeonji-204z', 502),
    ('ever01-yeonji-205z', 959),
    ('ever01-yeonji-206z', 992),
    ('ever01-yeonji-304a', 32),
    ('ever01-yeonji-305a', 184),
    ('ever01-yeonji-306a', 200),
    ('ever01-yeonji-307a', 184),
    ('ever01-yeonji-308a', 197),
    ('ever01-yeonji-309a', 943),
    ('ever01-yeonji-310z', 1895),
    ('ever01-yeonji-311z', 347),
    ('ever01-yeonji-317z', 999),
    ('ever01-yeonji-318z', 955),
    ('ever01-yeonji-319z', 961),
    ('ever01-yeonji-320z', 739),
    ('ever01-yeonji-326a', 693),
    ('ever01-yeonji-327a', 325),
    ('ever01-yeonji-330z', 1288),
    ('ever01-yeonji-331z', 1512),
    ('ever01-yeonji-332z', 853),
    ('ever01-yeonji-333z', 965),
    ('ever01-yeonji-339z', 640),
    ('ever01-yeonji-340z', 666),
    ('ever01-yeonji-341z', 770),
    ('ever01-yeonji-356z', 1538),
    ('ever01-yeonji-357z', 1419),
    ('ever01-yooyeon-100z', 2280),
    ('ever01-yooyeon-101z', 5522),
    ('ever01-yooyeon-102z', 4728),
    ('ever01-yooyeon-103z', 4573),
    ('ever01-yooyeon-104z', 4646),
    ('ever01-yooyeon-105z', 4679),
    ('ever01-yooyeon-106z', 4584),
    ('ever01-yooyeon-107z', 4661),
    ('ever01-yooyeon-108z', 4785),
    ('ever01-yooyeon-109z', 3569),
    ('ever01-yooyeon-110z', 3326),
    ('ever01-yooyeon-111z', 3365),
    ('ever01-yooyeon-112z', 3262),
    ('ever01-yooyeon-113z', 3316),
    ('ever01-yooyeon-114z', 3325),
    ('ever01-yooyeon-115z', 3368),
    ('ever01-yooyeon-116z', 3359),
    ('ever01-yooyeon-117z', 5155),
    ('ever01-yooyeon-118z', 4786),
    ('ever01-yooyeon-119z', 4893),
    ('ever01-yooyeon-120z', 4907),
    ('ever01-yooyeon-201z', 1013),
    ('ever01-yooyeon-202z', 1065),
    ('ever01-yooyeon-203z', 930),
    ('ever01-yooyeon-204z', 960),
    ('ever01-yooyeon-205z', 1676),
    ('ever01-yooyeon-301a', 684),
    ('ever01-yooyeon-302a', 649),
    ('ever01-yooyeon-303a', 496),
    ('ever01-yooyeon-305a', 269),
    ('ever01-yooyeon-306a', 292),
    ('ever01-yooyeon-307a', 254),
    ('ever01-yooyeon-308a', 257),
    ('ever01-yooyeon-309a', 893),
    ('ever01-yooyeon-311z', 334),
    ('ever01-yooyeon-315z', 1358),
    ('ever01-yooyeon-317z', 2268),
    ('ever01-yooyeon-318z', 2228),
    ('ever01-yooyeon-319z', 2242),
    ('ever01-yooyeon-320z', 1694),
    ('ever01-yooyeon-322a', 1388),
    ('ever01-yooyeon-324a', 662),
    ('ever01-yooyeon-326a', 741),
    ('ever01-yooyeon-327a', 329),
    ('ever01-yooyeon-332z', 910),
    ('ever01-yooyeon-333z', 1060),
    ('ever01-yooyeon-338z', 1351),
    ('ever01-yooyeon-339z', 706),
    ('ever01-yooyeon-340z', 660),
    ('ever01-yooyeon-341z', 823),
    ('ever01-yooyeon-356z', 2399),
    ('ever01-yooyeon-357z', 2213),
    ('ever01-yubin-100z', 2265),
    ('ever01-yubin-101z', 4308),
    ('ever01-yubin-102z', 3533),
    ('ever01-yubin-103z', 3624),
    ('ever01-yubin-104z', 3603),
    ('ever01-yubin-105z', 3580),
    ('ever01-yubin-106z', 3546),
    ('ever01-yubin-107z', 3495),
    ('ever01-yubin-108z', 3406),
    ('ever01-yubin-109z', 2546),
    ('ever01-yubin-110z', 2434),
    ('ever01-yubin-111z', 2438),
    ('ever01-yubin-112z', 2511),
    ('ever01-yubin-113z', 2342),
    ('ever01-yubin-114z', 2388),
    ('ever01-yubin-115z', 2393),
    ('ever01-yubin-116z', 2410),
    ('ever01-yubin-117z', 3789),
    ('ever01-yubin-118z', 3622),
    ('ever01-yubin-119z', 3528),
    ('ever01-yubin-120z', 3575),
    ('ever01-yubin-201z', 760),
    ('ever01-yubin-202z', 777),
    ('ever01-yubin-203z', 721),
    ('ever01-yubin-204z', 654),
    ('ever01-yubin-205z', 1239),
    ('ever01-yubin-305a', 207),
    ('ever01-yubin-306a', 181),
    ('ever01-yubin-307a', 212),
    ('ever01-yubin-308a', 200),
    ('ever01-yubin-309a', 874),
    ('ever01-yubin-311z', 305),
    ('ever01-yubin-317z', 1319),
    ('ever01-yubin-318z', 1219),
    ('ever01-yubin-319z', 1261),
    ('ever01-yubin-320z', 980),
    ('ever01-yubin-322a', 1327),
    ('ever01-yubin-324a', 627),
    ('ever01-yubin-325a', 744),
    ('ever01-yubin-327a', 326),
    ('ever01-yubin-332z', 971),
    ('ever01-yubin-333z', 993),
    ('ever01-yubin-338z', 1316),
    ('ever01-yubin-339z', 688),
    ('ever01-yubin-340z', 667),
    ('ever01-yubin-341z', 763),
    ('ever01-yubin-356z', 1782),
    ('ever01-yubin-357z', 1641)
);
