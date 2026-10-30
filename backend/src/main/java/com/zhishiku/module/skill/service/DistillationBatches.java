package com.zhishiku.module.skill.service;
import java.util.ArrayList;
import java.util.List;

/** 按字符预算完整分批，超长单份材料也分段保留，不只截取开头。 */
public final class DistillationBatches {
    private DistillationBatches() {}
    public record Material(String label, String content) {}
    public static List<String> pack(List<Material> materials,int budget) {
        if (budget < 1000) throw new IllegalArgumentException("材料预算过小");
        List<String> out = new ArrayList<>();
        StringBuilder batch = new StringBuilder();
        for (Material material : materials) {
            String content = material.content() == null ? "" : material.content();
            int offset=0, part=1;
            do {
                String prefix="\n\n## "+material.label()+"（材料分段 "+part++ +"）\n";
                int room=budget-prefix.length();
                int end=Math.min(content.length(),offset+room);
                if (end<content.length() && end>offset && Character.isHighSurrogate(content.charAt(end-1))) end--;
                String piece=prefix+content.substring(offset,end);
                if (batch.length()+piece.length()>budget && !batch.isEmpty()) { out.add(batch.toString());batch.setLength(0); }
                batch.append(piece);
                offset=end;
            } while (offset<content.length());
        }
        if (!batch.isEmpty()) out.add(batch.toString());
        return out;
    }
}
