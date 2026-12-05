const record = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const get = (object, key) => Object.hasOwn(object, key) ? object[key] : undefined;
const text = value => typeof value === 'string' || Number.isFinite(value) ? String(value) : '';
const number = value => /^-?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(text(value).trim()) ? Number(value) : NaN;
const seriesLabel = series => text(series.label) || series.dataKey;
const withUnit = (value, series) => text(series.valuePrefix) + value + text(series.valueSuffix);
const rounded = value => Number(value.toFixed(4));

function bars(labels, series, values, scale, plain) {
  const zero = scale(0);
  return '<div class="chat-chart-bars" aria-hidden="true" style="--chart-zero:' + zero + '%">'
    + labels.map((label, row) => '<div class="chat-chart-bar-group"><div class="chat-chart-category">' + plain(label) + '</div>'
      + series.map((item, index) => {
        const end = scale(values[row].numeric[index]);
        const length = rounded(Math.abs(end - zero));
        const start = Math.min(zero, end);
        const name = series.length > 1 ? '<span class="chat-chart-series-label">' + plain(seriesLabel(item)) + '</span>' : '';
        return '<div class="chat-chart-bar-row' + (series.length > 1 ? ' chat-chart-bar-multi' : '') + ' chat-chart-series-' + index + '">' + name
          + '<span class="chat-chart-bar-track"><i class="chat-chart-bar-fill" style="--chart-start:' + start
          + '%;--chart-length:' + length + '%"></i></span><span class="chat-chart-bar-value">' + plain(values[row].display[index]) + '</span></div>';
      }).join('') + '</div>').join('') + '</div>';
}

function lines(labels, series, values, scale, [low, high], { plain, escape }) {
  const x = index => rounded(10 + index * 620 / (labels.length - 1));
  const y = value => rounded(206 - scale(value) * 1.96);
  const legend = '<div class="chat-chart-legend">' + series.map((item, index) =>
    '<span class="chat-chart-series-' + index + '"><i></i>' + plain(seriesLabel(item)) + '</span>').join('') + '</div>';
  const plot = series.map((item, column) => {
    const points = values.map((row, index) => x(index) + ',' + y(row.numeric[column])).join(' ');
    const marks = values.map((row, index) => '<circle cx="' + x(index) + '" cy="' + y(row.numeric[column]) + '" r="3"><title>'
      + escape(labels[index] + ' · ' + seriesLabel(item) + ' · ' + row.display[column]) + '</title></circle>').join('');
    return '<g class="chat-chart-series-' + column + '"><polyline points="' + points + '" vector-effect="non-scaling-stroke"/>' + marks + '</g>';
  }).join('');
  const range = '<div class="chat-chart-y-axis"><span>' + plain(withUnit(high, series[0]))
    + '</span><span>' + plain(withUnit(low, series[0])) + '</span></div>';
  return '<div class="chat-chart-line" aria-hidden="true">' + legend
    + '<div class="chat-chart-line-plot">' + range + '<svg viewBox="0 0 640 216" preserveAspectRatio="none" focusable="false">'
    + '<path class="chat-chart-gridlines" d="M0 10H640 M0 108H640 M0 206H640" vector-effect="non-scaling-stroke"/>'
    + plot + '</svg><div class="chat-chart-axis-labels">' + labels.map(label => '<span>' + plain(label) + '</span>').join('') + '</div></div></div>';
}

function chartGraphic(chart, labels, rawValues, options) {
  const { series, chartType } = chart;
  const isBar = chartType === 'bar';
  if ((!isBar && chartType !== 'line') || series.length > 4 || labels.length > 12
      || (!isBar && labels.length < 2) || labels.some(label => !label.trim())) return '';
  // A single scale is meaningful only if the series share a unit.
  if (series.some(item => text(item.valuePrefix) !== text(series[0].valuePrefix)
      || text(item.valueSuffix) !== text(series[0].valueSuffix))) return '';
  const values = rawValues.map(row => row.map(number));
  const inputs = values.flat();
  if (inputs.some(value => !Number.isFinite(value))) return '';
  const minimum = number(chart.yAxisMin);
  const maximum = number(chart.yAxisMax);
  const low = Math.min(...inputs, Number.isFinite(minimum) ? minimum : Infinity, isBar ? 0 : Infinity);
  let high = Math.max(...inputs, Number.isFinite(maximum) ? maximum : -Infinity, isBar ? 0 : -Infinity);
  if (high === low) high += Math.abs(low) * .1 || 1;
  const range = high - low;
  if (!Number.isFinite(range) || range <= 0) return '';
  const scale = value => rounded((value - low) / range * 100);
  const displayValues = values.map((row, index) => ({
    numeric: row,
    display: rawValues[index].map((value, column) => withUnit(text(value), series[column])),
  }));
  if (!isBar) return lines(labels, series, displayValues, scale, [low, high], options);
  const axis = '<div class="chat-chart-range" aria-hidden="true"><span>' + options.plain(withUnit(low, series[0]))
    + '</span><span>' + options.plain(withUnit(high, series[0])) + '</span></div>';
  return bars(labels, series, displayValues, scale, options.plain) + axis;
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
  const graphic = chartGraphic(chart, labels, rawValues, options);
  const headings = chart.series.map(series => '<th scope="col">' + plain(seriesLabel(series)) + '</th>').join('');
  const rows = labels.map((label, index) => '<tr><th scope="row">' + plain(label) + '</th>'
    + rawValues[index].map((item, column) => {
      const value = text(item);
      return '<td>' + (value === '' ? '' : plain(withUnit(value, chart.series[column]))) + '</td>';
    }).join('') + '</tr>').join('');
  const table = '<div class="chat-markdown-table-wrap"><table><thead><tr><th scope="col">项目</th>' + headings
    + '</tr></thead><tbody>' + rows + '</tbody></table></div>';
  const meta = record(chart.meta) ? chart.meta : {};
  const note = key => text(meta[key]) ? '<div class="chat-rich-caption">' + plain(text(meta[key])) + '</div>' : '';
  const data = graphic ? '<details class="chat-chart-data"><summary>查看数据</summary>' + table + '</details>' : table;
  return '<figure class="chat-rich-chart"><figcaption class="chat-rich-title">' + plain(text(meta.title) || '图表数据')
    + '</figcaption>' + note('description') + graphic + note('footer') + data + '</figure>';
}
