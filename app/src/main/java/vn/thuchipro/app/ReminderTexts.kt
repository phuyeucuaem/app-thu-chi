package vn.thuchipro.app

/**
 * Kho lời nhắn của "Đồng tiền" (linh vật của app), giọng vui, hơi làm nũng và hơi "đòi nợ" cho dễ nhớ.
 * slot: 0 sáng, 1 trưa, 2 chiều, 3 tối, -1 dùng được cho mọi buổi.
 * kind: 0 bình thường, 1 chỉ dùng khi đang có chuỗi ngày ghi chép ({n} = số ngày), 2 chỉ dùng khi chuỗi đã đứt.
 * Mỗi lời nhắn có id riêng để app tránh lặp lại những câu vừa gửi.
 */
class Msg(val id: Int, val slot: Int, val kind: Int, val title: String, val body: String)

object ReminderTexts {
    val ALL: List<Msg> = listOf(
        // ---- Sáng ----
        Msg(101, 0, 0, "Chào buổi sáng, Đồng tiền đây! ☀️", "Đồng tiền thức dậy rồi, sổ chi tiêu của bạn thì vẫn đang ngủ. Có khoản nào là ghi liền nha!"),
        Msg(102, 0, 0, "Cà phê sáng bao nhiêu thế? ☕", "Ghi vào sổ ngay cho nóng, chỉ mất 10 giây thôi."),
        Msg(103, 0, 0, "Ngày mới, trang sổ mới 📒", "Khoản chi đầu tiên hôm nay là gì nào? Đồng tiền đang ngóng đây."),
        Msg(104, 0, 0, "Ăn sáng chưa bạn ơi? 🥖", "Ăn xong nhớ ghi nha, Đồng tiền nhớ dai lắm đó 😏"),
        Msg(105, 0, 0, "Đồng tiền gửi lời chào 🪙", "Hôm nay bạn định tiêu bao nhiêu? Ghi từng khoản nhỏ, cuối tháng đỡ giật mình."),
        Msg(106, 0, 0, "Buổi sáng là lúc nhớ rõ nhất 🧠", "Mua gì rồi thì ghi luôn, đừng đợi tối mới lục lại trí nhớ."),

        // ---- Trưa ----
        Msg(201, 1, 0, "Cơm trưa hết bao nhiêu rồi? 🍚", "Sổ chi tiêu vẫn trống trơn. Ghi một phát là xong."),
        Msg(202, 1, 0, "Đồng tiền đang đói... số liệu! 🍽️", "Hôm nay bạn chưa ghi khoản chi nào. Cho đồng tiền ăn một dòng đi mà."),
        Msg(203, 1, 0, "Này, đừng giả vờ quên 👀", "Ăn trưa xong rồi mà sổ chưa có gì. Đồng tiền thấy hết đó nha."),
        Msg(204, 1, 0, "Nhắc nhẹ thôi, thật sự là nhẹ 🪶", "Chưa có khoản chi nào hôm nay. Ghi nhanh trước khi quên nhé."),
        Msg(205, 1, 0, "Trà sữa hay cà phê vậy? 🧋", "Dù là gì thì cũng cho vào sổ nha, mỗi ly một dòng."),
        Msg(206, 1, 0, "Giờ nghỉ trưa cũng là giờ ghi sổ ⏰", "Chưa kịp ngủ thì ghi luôn khoản chi sáng nay đi."),

        // ---- Chiều ----
        Msg(301, 2, 0, "Chiều rồi mà sổ vẫn trống 😢", "Đồng tiền buồn xo. Ghi lại các khoản chi hôm nay đi bạn ơi."),
        Msg(302, 2, 0, "Xăng, trà đá, đi chợ... 🛵", "Tiền đi đâu hết rồi? Ghi lại để biết nhé."),
        Msg(303, 2, 0, "Còn vài tiếng nữa là hết ngày ⌛", "Giờ ghi thì còn nhớ, tối ghi thì hên xui đó nha."),
        Msg(304, 2, 0, "Đồng tiền hỏi nhỏ: hôm nay bạn tiêu gì? 🤔", "Mua gì cũng được, miễn là ghi vào sổ."),
        Msg(305, 2, 0, "Đi chợ chưa? 🛒", "Mua xong nhớ ghi lại nha, không là mai quên sạch."),
        Msg(306, 2, 0, "Tan ca rồi, ghi sổ thôi! 🎒", "Trên đường về, ghi luôn khoản chi hôm nay cho nhẹ đầu."),

        // ---- Tối ----
        Msg(401, 3, 0, "Chốt sổ cuối ngày nào 🌙", "Hôm nay chưa ghi khoản chi nào. 30 giây thôi, rồi ngủ ngon nhé."),
        Msg(402, 3, 0, "Đồng tiền sắp đi ngủ 😴", "Trước khi tắt đèn, ghi nốt chi tiêu hôm nay giúp đồng tiền nha."),
        Msg(403, 3, 0, "Mai bạn sẽ chẳng nhớ đâu 🫠", "Sáng nay ăn gì còn khó nhớ, huống chi cả ngày. Ghi ngay đi!"),
        Msg(404, 3, 0, "Hôm nay chưa có dòng nào trong sổ 📒", "Không tiêu gì thật à? Nếu vậy hãy bấm \"Hôm nay không chi\" bên dưới nhé."),
        Msg(405, 3, 0, "Đồng tiền đang giận nhẹ 😤", "Cả ngày không một khoản chi? Hoặc bạn tiết kiệm siêu đẳng, hoặc bạn quên ghi."),
        Msg(406, 3, 0, "Sắp hết ngày rồi bạn ơi ⏳", "Ghi vài khoản là xong, đừng để cuốn sổ ngủ quên cùng bạn."),

        // ---- Buổi nào cũng dùng được ----
        Msg(501, -1, 0, "Đồng tiền nhớ bạn 🥺", "Hôm nay chưa thấy bạn ghi khoản chi nào. Ghé qua một chút nha!"),
        Msg(502, -1, 0, "Một dòng thôi, hứa luôn 🤝", "Ghi một khoản chi là xong nhiệm vụ hôm nay."),
        Msg(503, -1, 0, "Tiền biết đi, sổ biết kể 💸", "Ghi lại để biết tiền của bạn đã đi đâu hôm nay."),
        Msg(504, -1, 0, "Thói quen nhỏ, ví dày hơn 💪", "Ghi chi tiêu mỗi ngày là cách tiết kiệm dễ nhất. Ghi ngay nào!"),
        Msg(505, -1, 0, "Bạn ơi, quên gì không? 🧐", "Sổ chi tiêu hôm nay vẫn trống đó."),
        Msg(506, -1, 0, "Ting ting! 🔔", "Lời nhắn thân thiện từ Đồng tiền: hôm nay bạn chưa ghi khoản chi nào."),
        Msg(507, -1, 0, "Mỗi khoản nhỏ đều đáng ghi 🪙", "Ly trà đá cũng là chi tiêu. Ghi vào sổ cho đủ bộ nha."),
        Msg(508, -1, 0, "Không ghi thì không biết 🤷", "Chỉ vài giây để biết tháng này tiền đã đi đâu."),
        Msg(509, -1, 0, "Đồng tiền lăn đi đâu rồi? 🪙", "Hôm nay chưa thấy khoản chi nào được ghi. Ghi lại để biết tiền lăn về đâu nhé."),
        Msg(510, -1, 0, "Tích tiểu thành đại 🪙", "Mỗi đồng ghi lại hôm nay là một bước giữ tiền cho bạn. Ghi ngay một khoản nào!"),

        // ---- Đang có chuỗi ngày ghi chép ----
        Msg(601, -1, 1, "🔥 Chuỗi {n} ngày đang chờ bạn!", "{n} ngày liền bạn đều ghi chi tiêu. Hôm nay đừng để đứt nha!"),
        Msg(602, -1, 1, "{n} ngày liên tiếp, đỉnh thật 💪", "Giữ phong độ nào, ghi khoản chi đầu tiên của hôm nay đi!"),
        Msg(603, -1, 1, "Đừng làm đứt chuỗi {n} ngày 🥶", "Đồng tiền tự hào về bạn lắm rồi. Ghi một khoản chi để giữ lửa nhé."),
        Msg(604, -1, 1, "Chuỗi {n} ngày đang nguy hiểm ⚠️", "Hôm nay chưa có dòng nào. Ghi ngay trước khi chuỗi tan thành mây khói!"),
        Msg(605, -1, 1, "Bạn đang cháy {n} ngày liên tục 🔥", "Cháy tiếp đi, đừng để ngọn lửa tắt giữa chừng."),
        Msg(606, 3, 1, "Sắp mất chuỗi {n} ngày rồi! 😱", "Còn ít giờ nữa là hết ngày. Ghi một khoản chi để giữ chuỗi nhé!"),
        Msg(607, 2, 1, "Chuỗi {n} ngày, chiều nay giữ nốt nhé 🛡️", "Một khoản chi thôi là chuỗi của bạn an toàn."),

        // ---- Chuỗi đã đứt, làm lại ----
        Msg(701, -1, 2, "Làm lại từ hôm nay nhé 🌱", "Chuỗi mới bắt đầu từ khoản chi đầu tiên. Ghi ngay một khoản nào!"),
        Msg(702, -1, 2, "Đồng tiền vẫn tin bạn 💚", "Hôm qua sổ hơi vắng, hôm nay mình bù lại nha. Ghi một khoản chi nào!"),
        Msg(703, -1, 2, "Ngày đầu của chuỗi mới 🚀", "Mở màn bằng khoản chi đầu tiên hôm nay nhé.")
    )

    /** Chọn một lời nhắn phù hợp buổi và chuỗi ngày, tránh các câu vừa gửi gần đây (recent). */
    fun pick(slot: Int, streak: Int, recent: List<Int>, rnd: java.util.Random): Msg {
        val eligible = ALL.filter { (it.slot == -1 || it.slot == slot) && (it.kind == 0 || (it.kind == 1 && streak >= 1) || (it.kind == 2 && streak == 0)) }
        // Câu về chuỗi ngày được nhân đôi cơ hội xuất hiện (như Duolingo luôn nhắc chuỗi)
        val weighted = eligible.flatMap { if (it.kind == 1) listOf(it, it) else listOf(it) }
        val fresh = weighted.filter { it.id !in recent }
        val pool = if (fresh.isEmpty()) weighted else fresh
        return pool[rnd.nextInt(pool.size)]
    }

    fun fill(text: String, streak: Int): String = text.replace("{n}", streak.toString())
}
