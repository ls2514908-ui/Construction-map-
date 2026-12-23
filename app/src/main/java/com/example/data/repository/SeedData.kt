package com.example.data.repository

import com.example.data.model.*

object SeedData {
    val saltilloZones: List<SaltilloZone> = listOf(
        SaltilloZone("z_centro", "Centro", "25000", 0.44f, 0.56f, false, 1.2),
        SaltilloZone("z_republica", "República", "25280", 0.40f, 0.36f, false, 3.4),
        SaltilloZone("z_sanpatricio", "San Patricio", "25204", 0.57f, 0.24f, false, 6.2),
        SaltilloZone("z_alpes", "Alpes", "25270", 0.54f, 0.39f, false, 4.1),
        SaltilloZone("z_virreyes", "Virreyes", "25230", 0.63f, 0.36f, false, 5.4),
        SaltilloZone("z_lourdes", "Lourdes", "25070", 0.47f, 0.77f, false, 5.0),
        SaltilloZone("z_mirasierra", "Mirasierra", "25016", 0.79f, 0.58f, false, 7.3),
        SaltilloZone("z_satelite", "Satélite", "25115", 0.22f, 0.66f, false, 6.1),
        SaltilloZone("z_guanajuato", "Guanajuato", "25286", 0.68f, 0.49f, false, 4.8),
        SaltilloZone("z_ramos", "Ramos Arizpe", "25900", 0.86f, 0.13f, true, 13.5),
        SaltilloZone("z_arteaga", "Arteaga", "25350", 0.90f, 0.76f, true, 15.8)
    )

    val tabuladorItems: List<TabuladorItem> = listOf(
        TabuladorItem("t_block", "Muro de block", Trade.ALBANILERIA, "m²", 260.0, 260.0, 310.0, "Cemex"),
        TabuladorItem("t_aplanado", "Aplanado", Trade.ALBANILERIA, "m²", 190.0, 190.0, 95.0, "Cemex"),
        TabuladorItem("t_firme", "Firme concreto", Trade.ALBANILERIA, "m²", 220.0, 220.0, 290.0, "Cemex"),
        TabuladorItem("t_loseta", "Loseta", Trade.ALBANILERIA, "m²", 210.0, 210.0, 360.0, "Truper"),
        TabuladorItem("t_pintura", "Pintura vinílica", Trade.PINTURA, "m²", 85.0, 85.0, 72.0, "Comex"),
        TabuladorItem("t_imper", "Impermeabilización", Trade.PINTURA, "m²", 110.0, 110.0, 135.0, "Comex"),
        TabuladorItem("t_fuga", "Fuga plomería", Trade.PLOMERIA, "serv", 450.0, 450.0, 180.0, "Rotoplas"),
        TabuladorItem("t_wc", "WC o lavabo", Trade.PLOMERIA, "pza", 550.0, 550.0, 1650.0, "Rotoplas"),
        TabuladorItem("t_salida_elec", "Salida eléctrica", Trade.ELECTRICIDAD, "salida", 380.0, 380.0, 240.0, "Square D"),
        TabuladorItem("t_luminaria", "Luminaria", Trade.ELECTRICIDAD, "pza", 320.0, 320.0, 420.0, "Square D"),
        TabuladorItem("t_tablaroca", "Tablaroca (1 cara)", Trade.TABLAROCA, "m²", 280.0, 280.0, 215.0, "Truper"),
        TabuladorItem("t_herreria", "Ajuste herrería", Trade.HERRERIA, "serv", 600.0, 600.0, 250.0, "Truper"),
        TabuladorItem("t_levantamiento", "Levantamiento arquitectónico", Trade.ARQUITECTURA, "m²", 35.0, 35.0, 0.0, "Arq. Técnico", true),
        TabuladorItem("t_ejecutivo", "Proyecto ejecutivo básico", Trade.ARQUITECTURA, "m²", 180.0, 180.0, 0.0, "Arq. Técnico", true)
    )

    val referenceMaterials: List<MaterialRef> = listOf(
        MaterialRef("m1", "Comex", "Vinimex Total Mate 19 L", "cubeta", 2490.0, "https://www.comex.com.mx/", "Tienda Comex Saltillo"),
        MaterialRef("m2", "Comex", "Top Aislante Impermeabilizante 5 años 19 L", "cubeta", 1980.0, "https://www.comex.com.mx/", "Tienda Comex V. Carranza"),
        MaterialRef("m3", "Cemex", "Cemento Tolteca Extra 50 kg", "bulto", 275.0, "https://www.cemexmexico.com/", "Distribuidor Cemex Saltillo"),
        MaterialRef("m4", "Rotoplas", "Tubería Tuboplus 20 mm (4 m)", "tramo", 185.0, "https://rotoplas.com.mx/", "Plomería Saltillo"),
        MaterialRef("m5", "Truper", "Llana dentada y nivel láser profesional", "kit", 1190.0, "https://www.truper.com/", "Ferretería Truper Centro"),
        MaterialRef("m6", "Square D", "Centro de carga QO 8 espacios + pastillas", "pza", 1680.0, "https://www.se.com/mx/es/", "Eléctrica del Norte Saltillo")
    )

    val contractors: List<ContractorProfile> = listOf(
        ContractorProfile(
            id = "c_1",
            businessName = "Constructora Saraperos",
            ownerName = "Ing. Ricardo Morales",
            trade = Trade.ALBANILERIA,
            isArchitect = false,
            phone = "844 218 4410",
            whatsappDigits = "528442184410",
            zoneId = "z_republica",
            zoneName = "República",
            rating = 4.9,
            completedWorks = 64,
            availability = AvailabilityStatus.DISPONIBLE,
            vehicle = VehicleType.PICKUP_VAN,
            activeWorksCount = 1,
            maxConcurrentWorks = 3,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.42f,
            mapY = 0.34f,
            etaMinutes = 14,
            reelViewsTotal = 18420,
            whatsappClicksTotal = 412,
            bio = "Especialistas en obra gris, muros de block, aplanados finos y loseta de gran formato en Saltillo.",
            clabe = "012078004512389014",
            avatarResKey = "masonry",
            emergencyAvailable = true,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 48000.0, 39000.0),
                MonthlyMetric("Ago", 62000.0, 51000.0),
                MonthlyMetric("Sep", 59000.0, 49500.0),
                MonthlyMetric("Oct", 78000.0, 68000.0),
                MonthlyMetric("Nov", 84000.0, 74500.0),
                MonthlyMetric("Dic", 92000.0, 81000.0)
            ),
            portfolio = listOf(
                PortfolioItem(
                    id = "p_1",
                    title = "Barda perimetral y fachada República",
                    projectDate = "Nov 2026",
                    zoneName = "República",
                    verifiedInApp = true,
                    imageResKey = "masonry",
                    beforeSummary = "Terreno abierto y barda dañada por humedad",
                    afterSummary = "Muro de block de 15 cm, aplanado floteado y acero negro"
                ),
                PortfolioItem(
                    id = "p_2",
                    title = "Remodelación interior San Patricio",
                    projectDate = "Oct 2026",
                    zoneName = "San Patricio",
                    verifiedInApp = true,
                    imageResKey = "interior",
                    beforeSummary = "Piso cerámico antiguo y muros con salitre",
                    afterSummary = "Loseta porcelánica gran formato y pintura Comex mate"
                ),
                PortfolioItem(
                    id = "p_3",
                    title = "Referencia fachada minimalista",
                    projectDate = "Referencia",
                    zoneName = "Alpes",
                    verifiedInApp = false,
                    imageResKey = "architect",
                    beforeSummary = "Propuesta conceptual",
                    afterSummary = "Acabado aparente y textura piedra"
                )
            ),
            reels = listOf(
                ReelItem("r_1", "c_1", "Colado de firme 65 m² en San Patricio", "San Patricio", 6420, 488, 28, "masonry"),
                ReelItem("r_2", "c_1", "Antes y después de sala en Alpes", "Alpes", 8150, 712, 34, "interior"),
                ReelItem("r_3", "c_1", "Nivel láser y plomeo de baño", "República", 3850, 290, 22, "plumbing")
            )
        ),
        ContractorProfile(
            id = "c_2",
            businessName = "Estudio Arquitectura Sierra",
            ownerName = "Arq. Valeria Domínguez",
            trade = Trade.ARQUITECTURA,
            isArchitect = true,
            phone = "844 390 1122",
            whatsappDigits = "528443901122",
            zoneId = "z_sanpatricio",
            zoneName = "San Patricio",
            rating = 4.95,
            completedWorks = 41,
            availability = AvailabilityStatus.DISPONIBLE,
            vehicle = VehicleType.MOTO_COMPACTO,
            activeWorksCount = 2,
            maxConcurrentWorks = 4,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.59f,
            mapY = 0.25f,
            etaMinutes = 18,
            reelViewsTotal = 24910,
            whatsappClicksTotal = 538,
            bio = "Levantamientos arquitectónicos, planos ejecutivos, dictámenes estructurales y supervisión de obra en Saltillo y Arteaga.",
            clabe = "014078001928374655",
            avatarResKey = "architect",
            emergencyAvailable = false,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 36000.0, 32000.0),
                MonthlyMetric("Ago", 44000.0, 38000.0),
                MonthlyMetric("Sep", 52000.0, 48000.0),
                MonthlyMetric("Oct", 61000.0, 56000.0),
                MonthlyMetric("Nov", 69000.0, 62000.0),
                MonthlyMetric("Dic", 75000.0, 69000.0)
            ),
            portfolio = listOf(
                PortfolioItem(
                    id = "p_4",
                    title = "Proyecto ejecutivo Casa Mirador",
                    projectDate = "Dic 2026",
                    zoneName = "San Patricio",
                    verifiedInApp = true,
                    imageResKey = "architect",
                    beforeSummary = "Ampliación de segundo nivel sin planos",
                    afterSummary = "Planos arquitectónicos, eléctricos e hidráulicos listos"
                ),
                PortfolioItem(
                    id = "p_5",
                    title = "Supervisión de acabados interiores",
                    projectDate = "Sep 2026",
                    zoneName = "Virreyes",
                    verifiedInApp = true,
                    imageResKey = "interior",
                    beforeSummary = "Obra negra residencial",
                    afterSummary = "Supervisión semanal hasta entrega llave en mano"
                )
            ),
            reels = listOf(
                ReelItem("r_4", "c_2", "Checklist de levantamiento con láser", "San Patricio", 12300, 1020, 41, "architect"),
                ReelItem("r_5", "c_2", "Cómo evitar grietas en losas en Saltillo", "Alpes", 12610, 1140, 36, "masonry")
            )
        ),
        ContractorProfile(
            id = "c_3",
            businessName = "HidroPro Plomería Norte",
            ownerName = "Luis Fernando Treviño",
            trade = Trade.PLOMERIA,
            isArchitect = false,
            phone = "844 156 7743",
            whatsappDigits = "528441567743",
            zoneId = "z_alpes",
            zoneName = "Alpes",
            rating = 4.8,
            completedWorks = 89,
            availability = AvailabilityStatus.DISPONIBLE,
            vehicle = VehicleType.MOTO_COMPACTO,
            activeWorksCount = 1,
            maxConcurrentWorks = 3,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.52f,
            mapY = 0.42f,
            etaMinutes = 11,
            reelViewsTotal = 14300,
            whatsappClicksTotal = 620,
            bio = "Detección de fugas urgentes 2h, termofusión Tuboplus Rotoplas e instalación de WC y lavabos con garantía.",
            clabe = "002078007123456789",
            avatarResKey = "plumbing",
            emergencyAvailable = true,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 29000.0, 26000.0),
                MonthlyMetric("Ago", 35000.0, 31000.0),
                MonthlyMetric("Sep", 38000.0, 35500.0),
                MonthlyMetric("Oct", 42000.0, 39000.0),
                MonthlyMetric("Nov", 47000.0, 44000.0),
                MonthlyMetric("Dic", 51000.0, 47500.0)
            ),
            portfolio = listOf(
                PortfolioItem(
                    id = "p_6",
                    title = "Línea de cobre y PEX baño principal",
                    projectDate = "Nov 2026",
                    zoneName = "Alpes",
                    verifiedInApp = true,
                    imageResKey = "plumbing",
                    beforeSummary = "Fuga oculta en regadera con baja presión",
                    afterSummary = "Reemplazo completo con cobre y prueba hidrostática"
                )
            ),
            reels = listOf(
                ReelItem("r_6", "c_3", "Instalación de manifold cobre + PEX", "Alpes", 9400, 815, 29, "plumbing")
            )
        ),
        ContractorProfile(
            id = "c_4",
            businessName = "Voltio Seguro Electricidad",
            ownerName = "Héctor Cavazos",
            trade = Trade.ELECTRICIDAD,
            isArchitect = false,
            phone = "844 412 8899",
            whatsappDigits = "528444128899",
            zoneId = "z_virreyes",
            zoneName = "Virreyes",
            rating = 4.7,
            completedWorks = 52,
            availability = AvailabilityStatus.AGENDA,
            vehicle = VehicleType.PICKUP_VAN,
            activeWorksCount = 3,
            maxConcurrentWorks = 3,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.65f,
            mapY = 0.34f,
            etaMinutes = 26,
            reelViewsTotal = 9180,
            whatsappClicksTotal = 284,
            bio = "Centros de carga Square D, balanceo de fases, salidas eléctricas e iluminación LED residencial y comercial.",
            clabe = "072078008877665544",
            avatarResKey = "interior",
            emergencyAvailable = false,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 31000.0, 27000.0),
                MonthlyMetric("Ago", 39000.0, 32000.0),
                MonthlyMetric("Sep", 41000.0, 36000.0),
                MonthlyMetric("Oct", 45000.0, 39000.0),
                MonthlyMetric("Nov", 48000.0, 42000.0),
                MonthlyMetric("Dic", 54000.0, 49000.0)
            ),
            portfolio = listOf(
                PortfolioItem(
                    id = "p_7",
                    title = "Iluminación empotrada y tablero QO",
                    projectDate = "Oct 2026",
                    zoneName = "Virreyes",
                    verifiedInApp = true,
                    imageResKey = "interior",
                    beforeSummary = "Pastillas obsoletas y sobrecarga en cocina",
                    afterSummary = "Centro Square D nuevo y 18 luminarias LED"
                )
            ),
            reels = listOf(
                ReelItem("r_7", "c_4", "Peinado limpio de tablero Square D", "Virreyes", 5320, 410, 25, "interior")
            )
        ),
        ContractorProfile(
            id = "c_5",
            businessName = "Pinturas y Acabados Coahuila",
            ownerName = "Jorge Armando Ruiz",
            trade = Trade.PINTURA,
            isArchitect = false,
            phone = "844 275 3019",
            whatsappDigits = "528442753019",
            zoneId = "z_centro",
            zoneName = "Centro",
            rating = 4.6,
            completedWorks = 73,
            availability = AvailabilityStatus.DISPONIBLE,
            vehicle = VehicleType.MOTO_COMPACTO,
            activeWorksCount = 1,
            maxConcurrentWorks = 4,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.45f,
            mapY = 0.58f,
            etaMinutes = 12,
            reelViewsTotal = 11200,
            whatsappClicksTotal = 340,
            bio = "Pintura vinílica Comex, impermeabilización térmica para clima extremo de Saltillo y resanes finos.",
            clabe = "058078001122334455",
            avatarResKey = "interior",
            emergencyAvailable = true,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 25000.0, 22000.0),
                MonthlyMetric("Ago", 32000.0, 28000.0),
                MonthlyMetric("Sep", 34000.0, 31000.0),
                MonthlyMetric("Oct", 37000.0, 34000.0),
                MonthlyMetric("Nov", 41000.0, 37000.0),
                MonthlyMetric("Dic", 46000.0, 42500.0)
            ),
            portfolio = listOf(
                PortfolioItem(
                    id = "p_8",
                    title = "Sala-comedor en blanco cálido mate",
                    projectDate = "Dic 2026",
                    zoneName = "Centro",
                    verifiedInApp = true,
                    imageResKey = "interior",
                    beforeSummary = "Muros con marcas y tonalidad desgastada",
                    afterSummary = "Dos manos Comex Vinimex + sellador"
                )
            ),
            reels = listOf(
                ReelItem("r_8", "c_5", "Impermeabilización 5 años en azotea", "Guanajuato", 6800, 520, 31, "masonry")
            )
        ),
        ContractorProfile(
            id = "c_6",
            businessName = "Tablaroca & Muros Express",
            ownerName = "Daniela Cepeda",
            trade = Trade.TABLAROCA,
            isArchitect = false,
            phone = "844 503 6190",
            whatsappDigits = "528445036190",
            zoneId = "z_guanajuato",
            zoneName = "Guanajuato",
            rating = 4.55,
            completedWorks = 29,
            availability = AvailabilityStatus.AGENDA,
            vehicle = VehicleType.CAMION_REMOLQUE,
            activeWorksCount = 2,
            maxConcurrentWorks = 3,
            strikes = 0,
            quarantined = false,
            suspended = false,
            mapX = 0.70f,
            mapY = 0.47f,
            etaMinutes = 22,
            reelViewsTotal = 7400,
            whatsappClicksTotal = 195,
            bio = "Plafones, cajillos LED, muros divisorios de Tablaroca acústica y entregas rápidas.",
            clabe = "021078004455667788",
            avatarResKey = "interior",
            emergencyAvailable = false,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 22000.0, 19000.0),
                MonthlyMetric("Ago", 26000.0, 21000.0),
                MonthlyMetric("Sep", 31000.0, 27000.0),
                MonthlyMetric("Oct", 34000.0, 31000.0),
                MonthlyMetric("Nov", 36000.0, 32500.0),
                MonthlyMetric("Dic", 40000.0, 36000.0)
            ),
            portfolio = listOf(),
            reels = listOf()
        ),
        ContractorProfile(
            id = "c_7",
            businessName = "Herrería Industrial del Desierto",
            ownerName = "Carlos Aguirre",
            trade = Trade.HERRERIA,
            isArchitect = false,
            phone = "844 688 9204",
            whatsappDigits = "528446889204",
            zoneId = "z_lourdes",
            zoneName = "Lourdes",
            rating = 3.85,
            completedWorks = 19,
            availability = AvailabilityStatus.OCUPADO,
            vehicle = VehicleType.PICKUP_VAN,
            activeWorksCount = 1,
            maxConcurrentWorks = 2,
            strikes = 2,
            quarantined = true,
            suspended = false,
            mapX = 0.48f,
            mapY = 0.76f,
            etaMinutes = 35,
            reelViewsTotal = 2100,
            whatsappClicksTotal = 42,
            bio = "Portones, protecciones y ajustes de herrería. Perfil actualmente en revisión (cuarentena preventiva).",
            clabe = "044078009988776655",
            avatarResKey = "masonry",
            emergencyAvailable = false,
            monthlyMetrics = listOf(
                MonthlyMetric("Jul", 15000.0, 11000.0),
                MonthlyMetric("Ago", 14000.0, 9000.0),
                MonthlyMetric("Sep", 12000.0, 8000.0),
                MonthlyMetric("Oct", 10000.0, 6000.0),
                MonthlyMetric("Nov", 9500.0, 5000.0),
                MonthlyMetric("Dic", 8000.0, 4500.0)
            ),
            portfolio = listOf(),
            reels = listOf()
        )
    )

    val clientContacts: List<ClientContact> = listOf(
        ClientContact("cl_1", "Mariana Garza", "San Patricio", "844 102 3344", 4.9, 5, false, false),
        ClientContact("cl_2", "Roberto Valdés", "República", "844 221 8900", 4.7, 3, false, false),
        ClientContact("cl_3", "Sofía Villarreal", "Alpes", "844 334 1155", 4.2, 2, true, true),
        ClientContact("cl_4", "Eduardo Mendoza", "Lourdes", "844 590 7781", 4.8, 4, false, false)
    )

    val initialProjects: List<ActiveProject> = listOf(
        ActiveProject(
            id = "pr_101",
            title = "Muro de block y aplanado patio",
            clientName = "Mariana Garza",
            clientZoneId = "z_sanpatricio",
            clientZoneName = "San Patricio",
            clientPhone = "844 102 3344",
            clientReputation = 4.9,
            contractorId = "c_1",
            contractorName = "Constructora Saraperos",
            trade = Trade.ALBANILERIA,
            vehicle = VehicleType.PICKUP_VAN,
            distanceKm = 5.8,
            isForeign = false,
            isUrgent2h = false,
            visitFeeMxn = 351.0,
            visitPaymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
            gpsArrivedAtMillis = System.currentTimeMillis() - 86_400_000L,
            quotedSubtotalMxn = 24800.0,
            includeIva = false,
            quoteHonestSeal = true,
            status = ProjectStatus.EN_PROCESO,
            annexes = listOf(
                ScopeChangeAnnex(
                    id = "ax_1",
                    conceptName = "Impermeabilización",
                    unit = "m²",
                    quantity = 18.0,
                    unitPriceMxn = 110.0,
                    extraDays = 1,
                    paymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
                    note = "Pretepetate adicional detectado al abrir muro.",
                    approvedByClient = true,
                    paid = false,
                    sealedHash = "CM-SLW-88F2A"
                )
            )
        ),
        ActiveProject(
            id = "pr_102",
            title = "Visita urgente por fuga en baño",
            clientName = "Eduardo Mendoza",
            clientZoneId = "z_lourdes",
            clientZoneName = "Lourdes",
            clientPhone = "844 590 7781",
            clientReputation = 4.8,
            contractorId = "c_3",
            contractorName = "HidroPro Plomería Norte",
            trade = Trade.PLOMERIA,
            vehicle = VehicleType.MOTO_COMPACTO,
            distanceKm = 6.4,
            isForeign = false,
            isUrgent2h = true,
            visitFeeMxn = 431.0,
            visitPaymentMethod = VisitPaymentMethod.EFECTIVO_AL_LLEGAR,
            quotedSubtotalMxn = 1450.0,
            includeIva = false,
            quoteHonestSeal = true,
            status = ProjectStatus.VISITA_AGENDADA
        ),
        ActiveProject(
            id = "pr_103",
            title = "Salidas eléctricas y centro de carga",
            clientName = "Sofía Villarreal",
            clientZoneId = "z_alpes",
            clientZoneName = "Alpes",
            clientPhone = "844 334 1155",
            clientReputation = 4.2,
            contractorId = "c_4",
            contractorName = "Voltio Seguro Electricidad",
            trade = Trade.ELECTRICIDAD,
            vehicle = VehicleType.PICKUP_VAN,
            distanceKm = 4.1,
            isForeign = false,
            isUrgent2h = false,
            visitFeeMxn = 327.0,
            visitPaymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
            quotedSubtotalMxn = 12400.0,
            includeIva = true,
            quoteHonestSeal = true,
            status = ProjectStatus.IMPAGO,
            annexes = listOf(
                ScopeChangeAnnex(
                    id = "ax_2",
                    conceptName = "Salida eléctrica",
                    unit = "salida",
                    quantity = 6.0,
                    unitPriceMxn = 380.0,
                    extraDays = 2,
                    paymentMethod = VisitPaymentMethod.TRANSFERENCIA_PREVIA,
                    note = "6 contactos extra solicitados para área de estudio.",
                    approvedByClient = true,
                    paid = false,
                    sealedHash = "CM-SLW-42D9C"
                )
            ),
            disputeOutcome = DisputeOutcome.OPEN_48H,
            disputeRemainingHours = 36,
            disputeRemainingMinutes = 25,
            clientEvidenceNote = "Solicité factura antes de liquidar el anexo extra.",
            contractorEvidenceNote = "Las 6 salidas quedaron instaladas y probadas con multímetro el jueves."
        )
    )

    val initialAlerts: List<PushAlert> = listOf(
        PushAlert(
            id = "al_seed_1",
            category = AlertCategory.DISPUTE_48H,
            severity = AlertSeverity.WARNING,
            title = "Disputa 48 h activa · Col. Alpes",
            message = "Sofía Villarreal vs. Voltio Seguro: aclara el anexo de 6 salidas eléctricas antes del cierre.",
            projectId = "pr_103",
            zoneName = "Alpes",
            targetTabName = "AI_ARBITER",
            countdownLabel = "36h 25m rest.",
            createdAtMillis = System.currentTimeMillis() - 9 * 60_000L,
            isRead = false
        ),
        PushAlert(
            id = "al_seed_2",
            category = AlertCategory.PAYMENT_CONFIRMED,
            severity = AlertSeverity.SUCCESS,
            title = "Comprobante de visita validado · San Patricio",
            message = "Mariana Garza adjuntó transferencia de $351 MXN (100% bonificable).",
            projectId = "pr_101",
            zoneName = "San Patricio",
            targetTabName = "OBRAS",
            createdAtMillis = System.currentTimeMillis() - 42 * 60_000L,
            isRead = false
        ),
        PushAlert(
            id = "al_seed_3",
            category = AlertCategory.GPS_ARRIVAL,
            severity = AlertSeverity.INFO,
            title = "Llegada GPS en ruta · Lourdes",
            message = "HidroPro Plomería Norte está próximo al domicilio de Eduardo Mendoza.",
            projectId = "pr_102",
            zoneName = "Lourdes",
            targetTabName = "OBRAS",
            createdAtMillis = System.currentTimeMillis() - 95 * 60_000L,
            isRead = true
        )
    )
}
