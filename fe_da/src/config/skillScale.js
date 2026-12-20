export const skillLevels = [
  { code: "B1", title: "Yếu", range: "1–2" },
  { code: "B2", title: "Trung bình", range: "3–4" },
  { code: "B3", title: "Trung bình khá", range: "5–6" },
  { code: "B4", title: "Khá", range: "7–8" },
  { code: "B5", title: "Tốt", range: "9–10" },
];

export function skillLevel(code) {
  return skillLevels.find(level => level.code === String(code ?? "").trim().toUpperCase().replace(/^P/, "B"));
}

export function skillTitle(code, fallback = "Chưa xếp hạng") {
  return skillLevel(code)?.title ?? fallback;
}

export function overallSkillLevel(score) {
  const value = Number(score);
  return Number.isInteger(value) && value >= 1 && value <= 10
    ? skillLevels[Math.floor((value - 1) / 2)]
    : undefined;
}

export function bookingSkillTitle(code, fallback = "Mọi trình độ") {
  return bookingSkillLevel(code)?.title ?? fallback;
}

export function bookingSkillLevel(code) {
  const value = String(code ?? "").trim();
  if (/^(?:[1-9]|10)$/.test(value)) return overallSkillLevel(value);
  return skillLevel(value);
}

export function bookingSkillRange(code, fallback = "Mọi trình độ") {
  const level = bookingSkillLevel(code);
  if (!level) return fallback;
  const index = skillLevels.indexOf(level);
  const allowed = skillLevels.slice(Math.max(0, index - 1), index + 2);
  return `${level.title} · Nhận ${allowed.map(item => item.title).join(", ")}`;
}

export function skillRange(code, fallback = "Mọi trình độ") {
  const level = skillLevel(code);
  return level ? `${level.title} · ${level.range} điểm` : fallback;
}

export function skillScore(score) {
  if (score == null || !Number.isFinite(Number(score))) return null;
  return Math.max(1, Math.min(10, Math.floor(Number(score) / 10) + 1));
}

export function skillBandFromScore(score) {
  const value = skillScore(score);
  return overallSkillLevel(value)?.code ?? null;
}

export function formatSkillScore(score) {
  const value = skillScore(score);
  return value == null ? "—" : `${value}/10`;
}

export function sessionAverageSkill(score) {
  if (score == null) return "Chưa có điểm trung bình";
  return 'Trình độ trung bình: ' + skillTitle(skillBandFromScore(score)) + ' (' + formatSkillScore(score) + ')';
}
