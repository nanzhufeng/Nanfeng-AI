const record = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const get = (object, key) => Object.hasOwn(object, key) ? object[key] : undefined;
const text = value => typeof value === 'string' || Number.isFinite(value) ? String(value) : '';
function number(value) {
  const normalized = text(value).trim().replace(/^−/, '-');
  return /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(normalized) ? Number(normalized) : NaN;
}
const seriesLabel = series => text(series.label) || series.dataKey;
const withUnit = (value, series) => text(series.valuePrefix) + value + text(series.valueSuffix);
const rounded = value => Number(value.toFixed(4));
const signName = value => value < 0 ? 'negative' : value > 0 ? 'positive' : 'zero';
const signAttribute = (signed, value) => signed && Number.isFinite(value) ? ' data-chart-sign="' + signName(value) + '"' : '';

function bars(labels, series, values, scale, [low, high], signed, plain) {
  const zero = scale(0);
  const multiple = series.length > 1;
  const classes = multiple ? 'chat-chart-bars chat-chart-bars-multi' : 'chat-chart-bars';
  const groups = labels.map((label, row) => '<div class="chat-chart-bar-group"><div class="chat-chart-category">' + plain(label) + '</div>'
      + series.map((item, index) => {
        const end = scale(values[row].numeric[index]);
        const length = rounded(Math.abs(end - zero));
        const start = Math.min(zero, end);
        const name = multiple ? '<span class="chat-chart-series-label">' + plain(seriesLabel(item)) + '</span>' : '';
        return '<div class="chat-chart-bar-row chat-chart-series-' + index + '"' + signAttribute(signed, values[row].numeric[index]) + '>' + name
          + '<svg class="chat-chart-bar-track" viewBox="0 0 100 8" preserveAspectRatio="none" focusable="false">'
          + '<rect class="chat-chart-bar-fill" x="' + start + '" y="0" width="' + length + '" height="8"/>'
          + '<path class="chat-chart-bar-zero" d="M' + zero + ' 0V8" vector-effect="non-scaling-stroke"/></svg>'
          + '<span class="chat-chart-bar-value">' + plain(values[row].display[index]) + '</span></div>';
      }).join('') + '</div>').join('');
  const axis = '<div class="chat-chart-range"><span' + signAttribute(signed, low) + '>' + plain(withUnit(low, series[0]))
    + '</span><span' + signAttribute(signed, high) + '>' + plain(withUnit(high, series[0])) + '</span></div>';
  return '<div class="' + classes + '" aria-hidden="true">' + groups + axis + '</div>';
}

function lineStroke(points, signed, zeroY) {
  const position = ({ x, y }) => x + ',' + y;
  const polyline = (points, attribute = '') => '<polyline' + attribute + ' points="'
    + points.map(position).join(' ') + '" vector-effect="non-scaling-stroke"/>';
  if (!signed) return polyline(points);
  const runs = [];
  const add = (from, to, value) => {
    const sign = signName(value);
    const last = runs.at(-1);
    if (last?.sign === sign) last.points.push(to);
    else runs.push({ sign, value, points: [from, to] });
  };
  for (let index = 1; index < points.length; index++) {
    const from = points[index - 1], to = points[index];
    if (from.value && to.value && signName(from.value) !== signName(to.value)) {
      const fraction = Math.abs(from.value) / (Math.abs(from.value) + Math.abs(to.value));
      const crossing = { x: rounded(from.x + (to.x - from.x) * fraction), y: zeroY };
      add(from, crossing, from.value);
      add(crossing, to, to.value);
    } else add(from, to, from.value || to.value);
  }
  return runs.map(run => polyline(run.points, signAttribute(true, run.value))).join('');
}

function lines(labels, series, values, scale, [low, high], signed, { plain, escape }) {
  const x = index => rounded(10 + index * 620 / (labels.length - 1));
  const y = value => rounded(206 - scale(value) * 1.96);
  const zeroY = y(0);
  const swatch = signed ? '<svg viewBox="0 0 32 8" aria-hidden="true"><path d="M0 4H32"/></svg>' : '<i></i>';
  const legend = '<div class="chat-chart-legend">' + series.map((item, index) =>
    '<span class="chat-chart-series-' + index + '">' + swatch + plain(seriesLabel(item)) + '</span>').join('') + '</div>';
  const plot = series.map((item, column) => {
    const points = values.map((row, index) => ({ x: x(index), y: y(row.numeric[column]), value: row.numeric[column] }));
    const marks = points.map((point, index) => '<circle' + signAttribute(signed, point.value)
      + ' cx="' + point.x + '" cy="' + point.y + '" r="3"><title>'
      + escape(labels[index] + ' · ' + seriesLabel(item) + ' · ' + values[index].display[column]) + '</title></circle>').join('');
    return '<g class="chat-chart-series-' + column + '">' + lineStroke(points, signed, zeroY) + marks + '</g>';
  }).join('');
  const range = '<div class="chat-chart-y-axis"><span' + signAttribute(signed, high) + '>' + plain(withUnit(high, series[0]))
    + '</span><span' + signAttribute(signed, low) + '>' + plain(withUnit(low, series[0])) + '</span></div>';
  const zeroLine = signed ? '<path class="chat-chart-zero-line" d="M0 ' + zeroY + 'H640" vector-effect="non-scaling-stroke"/>' : '';
  return '<div class="chat-chart-line"' + (signed ? ' data-chart-signed' : '') + ' aria-hidden="true">' + legend
    + '<div class="chat-chart-line-plot">' + range + '<svg viewBox="0 0 640 216" preserveAspectRatio="none" focusable="false">'
    + '<path class="chat-chart-gridlines" d="M0 10H640 M0 108H640 M0 206H640" vector-effect="non-scaling-stroke"/>' + zeroLine
    + plot + '</svg><div class="chat-chart-axis-labels">' + labels.map(label => '<span>' + plain(label) + '</span>').join('') + '</div></div></div>';
}

function chartGraphic(chart, labels, rawValues, values, comparable, signed, options) {
  const { series, chartType } = chart;
  const isBar = chartType === 'bar';
  if ((!isBar && chartType !== 'line') || series.length > 4 || labels.length > 12
      || (!isBar && labels.length < 2) || labels.some(label => !label.trim())) return '';
  // A single scale is meaningful only if the series share a unit.
  if (!comparable) return '';
  const inputs = values.flat();
  if (inputs.some(value => !Number.isFinite(value))) return '';
  const minimum = number(chart.yAxisMin);
  const maximum = number(chart.yAxisMax);
  const includesZero = isBar || signed;
  const low = Math.min(...inputs, Number.isFinite(minimum) ? minimum : Infinity, includesZero ? 0 : Infinity);
  let high = Math.max(...inputs, Number.isFinite(maximum) ? maximum : -Infinity, includesZero ? 0 : -Infinity);
  if (high === low) high += Math.abs(low) * .1 || 1;
  const range = high - low;
  if (!Number.isFinite(range) || range <= 0) return '';
  const scale = value => rounded((value - low) / range * 100);
  const displayValues = values.map((row, index) => ({
    numeric: row,
    display: rawValues[index].map((value, column) => withUnit(text(value), series[column])),
  }));
  if (!isBar) return lines(labels, series, displayValues, scale, [low, high], signed, options);
  return bars(labels, series, displayValues, scale, [low, high], signed, options.plain);
}

export function renderAssistantChart(input, options) {
  if (!record(input) || typeof input.xKey !== 'string' || !Array.isArray(input.series) || !Array.isArray(input.data)
      || !input.series.length || !input.data.length || input.series.length > 32 || input.data.length > 1000
      || !input.series.every(series => record(series) && typeof series.dataKey === 'string') || !input.data.every(record)) return null;
  const chart = { ...input, series: input.series.map(series => ({
    ...series, valuePrefix: series.valuePrefix ?? input.valuePrefix, valueSuffix: series.valueSuffix ?? input.valueSuffix,
  })) };
  const { plain } = options;
  const labels = chart.data.map(row => text(get(row, chart.xKey)));
  const rawValues = chart.data.map(row => chart.series.map(series => get(row, series.dataKey)));
  const values = rawValues.map(row => row.map(number));
  const comparable = chart.series.every(item => text(item.valuePrefix) === text(chart.series[0].valuePrefix)
    && text(item.valueSuffix) === text(chart.series[0].valueSuffix));
  const hasNegative = values.some(row => row.some(value => Number.isFinite(value) && value < 0));
  const signed = comparable && (hasNegative || number(chart.yAxisMin) < 0 || number(chart.yAxisMax) < 0);
  const signedColumns = chart.series.map((_, column) => signed || (!comparable
    && values.some(row => Number.isFinite(row[column]) && row[column] < 0)));
  const graphic = chartGraphic(chart, labels, rawValues, values, comparable, signed, options);
  const headings = chart.series.map(series => '<th scope="col">' + plain(seriesLabel(series)) + '</th>').join('');
  const rows = labels.map((label, index) => '<tr><th scope="row">' + plain(label) + '</th>'
    + rawValues[index].map((item, column) => {
      const value = text(item);
      return '<td' + signAttribute(signedColumns[column], values[index][column]) + '>'
        + (value === '' ? '' : plain(withUnit(value, chart.series[column]))) + '</td>';
    }).join('') + '</tr>').join('');
  const table = '<div class="chat-markdown-table-wrap"><table><thead><tr><th scope="col">项目</th>' + headings
    + '</tr></thead><tbody>' + rows + '</tbody></table></div>';
  const meta = record(chart.meta) ? chart.meta : {};
  const note = key => text(meta[key]) ? '<div class="chat-rich-caption">' + plain(text(meta[key])) + '</div>' : '';
  const data = graphic ? '<details class="chat-chart-data"><summary>查看数据</summary>' + table + '</details>' : table;
  return '<figure class="chat-rich-chart"><figcaption class="chat-rich-title">' + plain(text(meta.title) || '图表数据')
    + '</figcaption>' + note('description') + graphic + note('footer') + data + '</figure>';
}
