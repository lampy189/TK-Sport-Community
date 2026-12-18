import { overallSkillLevel } from "../../config/skillScale";

const scores = Array.from({ length: 10 }, (_, index) => index + 1);

export default function OverallSkillScoreField({ value, onChange, label = "Điểm tổng (1–10)", disabled }) {
  return (
    <label>
      {label}
      <select required value={value} onChange={event => onChange(event.target.value)} disabled={disabled}>
        <option value="">Chọn điểm</option>
        {scores.map(score => (
          <option key={score} value={score}>{score} · {overallSkillLevel(score).title}</option>
        ))}
      </select>
    </label>
  );
}
